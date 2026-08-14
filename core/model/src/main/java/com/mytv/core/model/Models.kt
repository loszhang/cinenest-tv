package com.mytv.core.model

enum class FileType {
    FOLDER,
    VIDEO,
    SUBTITLE,
    OTHER
}

data class FileNode(
    val id: String,
    val name: String,
    val path: String,
    val size: Long = 0L,
    val isDirectory: Boolean = false,
    val type: FileType = FileType.OTHER,
    val updatedAt: Long = 0L
)

enum class MediaType {
    MOVIE,
    TV_SHOW,
    EPISODE
}

data class MediaItem(
    val id: String,
    val title: String,
    val originalTitle: String = "",
    val mediaType: MediaType = MediaType.MOVIE,
    val tmdbId: Int = 0,
    val posterPath: String = "",
    val backdropPath: String = "",
    val overview: String = "",
    val rating: Double = 0.0,
    val releaseYear: String = "",
    val tvShowTitle: String = "",
    val seasonNumber: Int = 0,
    val episodeNumber: Int = 0,
    val playPath: String = "",
    val lastPlayPositionMs: Long = 0L,
    val durationMs: Long = 0L,
    val updatedAt: Long = System.currentTimeMillis(),
    val episodeCount: Int = 0,
)

data class StorageConfig(
    val baseUrl: String,
    val token: String = "",
    val username: String = "",
    val password: String = ""
)

sealed class Result<out T> {
    data class Success<out T>(val data: T) : Result<T>()
    data class Error(val code: Int, val message: String, val cause: Throwable? = null) : Result<Nothing>()
}

/** 全局播放 UA（换链与 ExoPlayer 必须一致，见 design-openlist-115-v1.md §4/§6.2）。 */
const val DEFAULT_PLAYBACK_UA = "MyTV/0.1.0 (Linux; Android TV) OpenListClient/1.0"

// ---- 媒体库扫描进度 ----

/** 扫描进度（跨模块共享）。 */
data class ScanProgress(
    val isScanning: Boolean = false,
    val total: Int = 0,
    val scanned: Int = 0,
    val matched: Int = 0,
    val failed: Int = 0,
    val skippedMatched: Int = 0,
    val preserved: Int = 0,
    val currentFile: String = "",
)

// ---- 弹幕领域模型（design-openlist-115-v1.md §7.3） ----

/** 单条弹幕。 */
data class DanmakuItem(
    val timeMs: Long,
    val text: String,
    val mode: Int,          // 1=滚动, 4=底部, 5=顶部
    val colorArgb: Int,
)

/** 弹幕剧集引用（match/search/bangumi 返回）。 */
data class DanmakuEpisodeRef(
    val episodeId: Long,
    val animeId: Long?,
    val animeTitle: String,
    val episodeTitle: String,
    val sourceLabel: String? = null,
)

/** 搜索作品简要。 */
data class DanmakuAnimeBrief(
    val animeId: Long,
    val title: String,
    val type: String,
)

/** 弹幕加载状态。 */
sealed interface DanmakuLoadState {
    data object Idle : DanmakuLoadState
    data object Matching : DanmakuLoadState
    data object LoadingComments : DanmakuLoadState
    data class Ready(val count: Int) : DanmakuLoadState
    data object Empty : DanmakuLoadState
    data class Error(val message: String) : DanmakuLoadState
}

/** 弹幕源接口（可替换 baseUrl 支持官方/自建）。 */
interface DanmakuSource {
    suspend fun match(fileName: String, fileSize: Long, fileHash: String?, durationSec: Double?): List<DanmakuEpisodeRef>
    suspend fun searchAnime(keyword: String): List<DanmakuAnimeBrief>
    suspend fun listEpisodes(animeId: Long): List<DanmakuEpisodeRef>
    suspend fun fetchComments(episodeId: Long): List<DanmakuItem>
}

interface CloudStorage {
    suspend fun login(config: StorageConfig): Result<String>
    suspend fun listFiles(path: String): Result<List<FileNode>>
    suspend fun getPlayUrl(path: String): Result<String>
}
