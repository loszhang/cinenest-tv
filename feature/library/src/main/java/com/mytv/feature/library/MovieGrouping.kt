package com.mytv.feature.library

import com.mytv.core.database.MediaEntity

/**
 * 电影库聚合键：同一个 TMDB 影片可能对应多个清晰度、字幕组或来源文件，
 * 这些文件应只显示一张电影卡；具体版本在电影详情页中选择。
 */
internal fun movieGroupKey(entity: MediaEntity): String {
    if (entity.tmdbId > 0) return "tmdb:${entity.tmdbId}"
    return movieGroupKey(entity.title, entity.releaseYear, entity.playPath)
}

internal fun movieGroupKey(
    tmdbId: Int,
    title: String,
    releaseYear: String = "",
    playPath: String = "",
): String {
    if (tmdbId > 0) return "tmdb:$tmdbId"
    return movieGroupKey(title, releaseYear, playPath)
}

internal fun movieGroupKey(title: String, releaseYear: String = "", playPath: String = ""): String {
    val source = title.ifBlank { playPath.substringAfterLast('/').substringBeforeLast('.') }
    val normalizedTitle = source
        .lowercase()
        .replace(Regex("[^\\p{L}\\p{N}]"), "")
    val year = releaseYear.filter { it.isDigit() }
    return "unmatched:$normalizedTitle:$year"
}

/**
 * 将同一部电影的多个文件版本合并为一个代表条目。
 * 代表优先选择有观看进度的版本，其次选择元数据完整且最近更新的版本。
 */
fun groupMovies(entities: List<MediaEntity>): List<Pair<MediaEntity, List<MediaEntity>>> {
    val groups = LinkedHashMap<String, MutableList<MediaEntity>>()
    entities.forEach { entity ->
        groups.getOrPut(movieGroupKey(entity)) { mutableListOf() }.add(entity)
    }
    return groups.values.map { group ->
        val representative = group.maxWithOrNull(
            compareBy<MediaEntity> { it.lastPlayPositionMs > 0 }
                .thenBy { it.tmdbId > 0 }
                .thenBy { it.posterPath.isNotBlank() }
                .thenBy { it.backdropPath.isNotBlank() }
                .thenBy { it.updatedAt },
        ) ?: group.first()
        representative to group.sortedWith(
            compareByDescending<MediaEntity> { it.lastPlayPositionMs > 0 }
                .thenByDescending { it.updatedAt },
        )
    }
}
