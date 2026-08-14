package com.mytv.feature.library

import com.mytv.core.database.MediaDao
import com.mytv.core.database.toMediaItem
import com.mytv.core.database.MediaEntity
import com.mytv.core.model.MediaItem
import com.mytv.core.model.MediaType
import com.mytv.core.model.ScanProgress
import com.mytv.core.model.StorageConfig
import com.mytv.library.scraper.TmdbScraper
import com.mytv.storage.openlist.OpenListStorage
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * 媒体库 ViewModel（Phase 3）：
 * - 从 Room 读电影 / 剧集 / 继续观看 / 未识别
 * - 管理 MediaLibraryScanner 的扫描进度
 */
class LibraryViewModel(
    private val dao: MediaDao,
) {
    private val scanner = MediaLibraryScanner(
        cloudStorage = OpenListStorage(),
        scraper = TmdbScraper(),
        dao = dao,
    )

    /** 首页最近添加也按作品聚合，避免同一电影的多个版本重复出现。 */
    val allMedia: Flow<List<MediaItem>> =
        dao.getAll().map { list ->
            val movieItems = groupMovies(list.filter { it.mediaType == MediaType.MOVIE })
                .map { (representative, _) -> representative.toMediaItem() }
            val showItems = groupEpisodes(list.filter { it.mediaType == MediaType.EPISODE })
                .map { (representative, count) -> representative.toMediaItem().copy(episodeCount = count) }
            (movieItems + showItems).sortedByDescending { it.updatedAt }
        }

    /** 同一 TMDB 电影的多个清晰度/来源版本合并为一张卡。 */
    val movies: Flow<List<MediaItem>> =
        dao.getByType(MediaType.MOVIE).map { list ->
            groupMovies(list).map { (representative, _) ->
                // 版本列表在详情页按 tmdbId 查询；这里保留代表版本作为默认播放项。
                representative.toMediaItem()
            }
        }

    /** 电影详情页使用：返回同一电影的全部文件版本。 */
    fun movieVersions(item: MediaItem): Flow<List<MediaItem>> =
        dao.getByType(MediaType.MOVIE).map { list ->
            list.filter { movieGroupKey(it) == movieGroupKey(item.tmdbId, item.title, item.releaseYear, item.playPath) }
                .sortedWith(
                    compareByDescending<MediaEntity> { it.lastPlayPositionMs > 0 }
                        .thenByDescending { it.updatedAt },
                )
                .map { it.toMediaItem() }
        }

    val tvShows: Flow<List<MediaItem>> =
        dao.getByType(MediaType.EPISODE).map { list ->
            // 同一部剧聚合为一个条目（跨季合并），卡片/详情使用纯剧名
            groupEpisodes(list).map { (entity, count) ->
                entity.toMediaItem().copy(episodeCount = count)
            }
        }

    val continueWatching: Flow<List<MediaItem>> =
        dao.getContinueWatching().map { list -> list.map { it.toMediaItem() } }

    val unmatchedCount: Flow<Int> = dao.getUnmatchedCount()

    /** 某剧的全部集（按季/集排序），兼容旧扫描数据中“剧名/剧名 年份”不一致的情况。 */
    fun episodesOf(item: MediaItem): Flow<List<MediaItem>> {
        val aliases = item.showTitleAliases()
        return if (aliases.isEmpty() && item.tmdbId <= 0) {
            kotlinx.coroutines.flow.flowOf(emptyList())
        } else {
            dao.getEpisodesByShow(aliases, item.tmdbId)
                .map { list -> list.map { it.toMediaItem() } }
        }
    }

    /** 剧集的下一集（跨季）。非剧集或无下一集返回 null。 */
    fun nextEpisode(item: MediaItem): Flow<MediaItem?> =
        if (item.mediaType != MediaType.EPISODE) {
            kotlinx.coroutines.flow.flowOf(null)
        } else {
            dao.getNextEpisode(item.showTitleAliases(), item.tmdbId, item.seasonNumber, item.episodeNumber)
                .map { entity -> entity?.toMediaItem() }
        }

    val scanProgress: kotlinx.coroutines.flow.StateFlow<ScanProgress> = scanner.progress

    suspend fun startScan(
        config: StorageConfig,
        rootPath: String,
        tmdbApiKey: String,
        forceRescan: Boolean = false,
        matcherUrl: String = "",
    ) {
        scanner.scan(config, rootPath, tmdbApiKey, forceRescan, matcherUrl)
    }

    /** 停止当前扫描/重扫。 */
    fun stopScan() {
        scanner.stopScan()
    }

    suspend fun updatePlayPosition(id: String, positionMs: Long, durationMs: Long) {
        dao.updatePlayPosition(id, positionMs, durationMs)
    }
}

private val episodeSuffix = Regex("\\s+S\\d{1,2}E\\d{1,3}.*$", RegexOption.IGNORE_CASE)
private val trailingYear = Regex("\\s+(?:19|20)\\d{2}$")

private fun MediaItem.showTitleAliases(): List<String> {
    val sourceTitles = listOf(
        tvShowTitle,
        title.replace(episodeSuffix, "").trim(),
    ).filter { it.isNotBlank() }

    return buildList {
        sourceTitles.forEach { source ->
            add(source)
            val withoutYear = source.replace(trailingYear, "").trim()
            if (withoutYear.isNotBlank()) add(withoutYear)
            if (releaseYear.matches(Regex("(?:19|20)\\d{2}"))) {
                add("$withoutYear $releaseYear")
            }
        }
    }.distinct()
}
