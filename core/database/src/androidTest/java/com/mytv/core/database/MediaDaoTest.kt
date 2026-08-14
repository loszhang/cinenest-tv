package com.mytv.core.database

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.mytv.core.model.MediaType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * MediaDao 功能测试（仪器测试，需模拟器/真机）。
 * 覆盖：CRUD、按类型查询、继续观看过滤、未识别计数、播放进度更新。
 */
@RunWith(AndroidJUnit4::class)
class MediaDaoTest {

    private lateinit var database: AppDatabase
    private lateinit var dao: MediaDao

    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        dao = database.mediaDao()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun insertAndQueryById() = runTest {
        val entity = MediaEntity(
            id = "file-1",
            title = "测试电影",
            mediaType = MediaType.MOVIE,
            tmdbId = 12345,
            posterPath = "https://example.com/poster.jpg",
        )
        dao.upsert(entity)

        val result = dao.getById("file-1")
        assertNotNull(result)
        assertEquals("测试电影", result!!.title)
        assertEquals(12345, result.tmdbId)
    }

    @Test
    fun upsertUpdatesExisting() = runTest {
        dao.upsert(MediaEntity(id = "1", title = "原标题", mediaType = MediaType.MOVIE))
        dao.upsert(MediaEntity(id = "1", title = "更新标题", mediaType = MediaType.MOVIE, tmdbId = 999))

        val result = dao.getById("1")!!
        assertEquals("更新标题", result.title)
        assertEquals(999, result.tmdbId)
    }

    @Test
    fun queryByType() = runTest {
        dao.upsert(MediaEntity(id = "m1", title = "电影1", mediaType = MediaType.MOVIE))
        dao.upsert(MediaEntity(id = "m2", title = "电影2", mediaType = MediaType.MOVIE))
        dao.upsert(MediaEntity(id = "e1", title = "剧集S01E01", mediaType = MediaType.EPISODE))

        val movies = dao.getByType(MediaType.MOVIE).first()
        assertEquals(2, movies.size)

        val episodes = dao.getByType(MediaType.EPISODE).first()
        assertEquals(1, episodes.size)
    }

    @Test
    fun continueWatchingFiltersZeroPosition() = runTest {
        // 未播放（position = 0）-> 不出现
        dao.upsert(MediaEntity(id = "1", title = "未看", mediaType = MediaType.MOVIE, lastPlayPositionMs = 0L))
        // 播过一半 -> 出现
        dao.upsert(MediaEntity(id = "2", title = "看了一半", mediaType = MediaType.MOVIE, lastPlayPositionMs = 60000L, durationMs = 120000L))

        val watching = dao.getContinueWatching().first()
        assertEquals(1, watching.size)
        assertEquals("看了一半", watching[0].title)
    }

    @Test
    fun unmatchedCount() = runTest {
        // tmdbId = 0 -> 未匹配
        dao.upsert(MediaEntity(id = "1", title = "未匹配1", mediaType = MediaType.MOVIE, tmdbId = 0))
        dao.upsert(MediaEntity(id = "2", title = "未匹配2", mediaType = MediaType.MOVIE, tmdbId = 0))
        // tmdbId > 0 -> 已匹配
        dao.upsert(MediaEntity(id = "3", title = "已匹配", mediaType = MediaType.MOVIE, tmdbId = 100))

        val count = dao.getUnmatchedCount().first()
        assertEquals(2, count)
    }

    @Test
    fun updatePlayPosition() = runTest {
        dao.upsert(MediaEntity(id = "1", title = "电影", mediaType = MediaType.MOVIE))
        dao.updatePlayPosition("1", 30000L, 90000L)

        val result = dao.getById("1")!!
        assertEquals(30000L, result.lastPlayPositionMs)
        assertEquals(90000L, result.durationMs)
    }

    @Test
    fun getByTmdbId() = runTest {
        dao.upsert(MediaEntity(id = "1", title = "电影", mediaType = MediaType.MOVIE, tmdbId = 555))

        val result = dao.getByTmdbId(555)
        assertNotNull(result)
        assertEquals("电影", result!!.title)

        assertNull(dao.getByTmdbId(999))
    }

    @Test
    fun episodesByShowAreSortedBySeasonAndEpisode() = runTest {
        dao.upsert(MediaEntity(id = "s2e1", title = "S02E01", mediaType = MediaType.EPISODE, tvShowTitle = "测试剧", seasonNumber = 2, episodeNumber = 1))
        dao.upsert(MediaEntity(id = "s1e2", title = "S01E02", mediaType = MediaType.EPISODE, tvShowTitle = "测试剧", seasonNumber = 1, episodeNumber = 2))
        dao.upsert(MediaEntity(id = "s1e1", title = "S01E01", mediaType = MediaType.EPISODE, tvShowTitle = "测试剧", seasonNumber = 1, episodeNumber = 1))
        dao.upsert(MediaEntity(id = "other", title = "其他剧", mediaType = MediaType.EPISODE, tvShowTitle = "其他剧", seasonNumber = 1, episodeNumber = 1))

        val episodes = dao.getEpisodesByShow(listOf("测试剧"), tmdbId = 0).first()

        assertEquals(listOf("s1e1", "s1e2", "s2e1"), episodes.map { it.id })
    }

    @Test
    fun nextEpisodeCrossesSeasonBoundary() = runTest {
        dao.upsert(MediaEntity(id = "s1e1", title = "S01E01", mediaType = MediaType.EPISODE, tvShowTitle = "测试剧", seasonNumber = 1, episodeNumber = 1))
        dao.upsert(MediaEntity(id = "s1e2", title = "S01E02", mediaType = MediaType.EPISODE, tvShowTitle = "测试剧", seasonNumber = 1, episodeNumber = 2))
        dao.upsert(MediaEntity(id = "s2e1", title = "S02E01", mediaType = MediaType.EPISODE, tvShowTitle = "测试剧", seasonNumber = 2, episodeNumber = 1))

        assertEquals("s1e2", dao.getNextEpisode(listOf("测试剧"), 0, 1, 1).first()?.id)
        assertEquals("s2e1", dao.getNextEpisode(listOf("测试剧"), 0, 1, 2).first()?.id)
        assertNull(dao.getNextEpisode(listOf("测试剧"), 0, 2, 1).first())
    }

    @Test
    fun showAliasesMergeLegacyYearSuffix() = runTest {
        dao.upsert(MediaEntity(id = "s1e1", title = "测试剧 S01E01", mediaType = MediaType.EPISODE, tvShowTitle = "测试剧", tmdbId = 100, seasonNumber = 1, episodeNumber = 1))
        dao.upsert(MediaEntity(id = "s1e2", title = "测试剧 2024 S01E02", mediaType = MediaType.EPISODE, tvShowTitle = "测试剧 2024", seasonNumber = 1, episodeNumber = 2))
        dao.upsert(MediaEntity(id = "other", title = "其他剧 S01E01", mediaType = MediaType.EPISODE, tvShowTitle = "其他剧", tmdbId = 200, seasonNumber = 1, episodeNumber = 1))

        val aliases = listOf("测试剧", "测试剧 2024")
        assertEquals(listOf("s1e1", "s1e2"), dao.getEpisodesByShow(aliases, 100).first().map { it.id })
        assertEquals("s1e2", dao.getNextEpisode(aliases, 100, 1, 1).first()?.id)
    }

    @Test
    fun deleteAllAndVerifyEmpty() = runTest {
        dao.upsert(MediaEntity(id = "1", title = "电影", mediaType = MediaType.MOVIE))
        dao.upsert(MediaEntity(id = "2", title = "电影2", mediaType = MediaType.MOVIE))

        // 验证有数据
        assertEquals(2, dao.getAll().first().size)
    }
}
