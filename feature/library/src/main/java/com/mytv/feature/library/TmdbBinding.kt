package com.mytv.feature.library

import com.mytv.core.database.MediaEntity
import com.mytv.core.model.MediaType
import com.mytv.library.scraper.ParsedMediaInfo
import com.mytv.library.scraper.TmdbSearchResult

/**
 * TMDB 手动匹配绑定（ui-ia-v1.md §4.9）。
 * 以 TMDB 识别结果（chosen.isTvShow）为准决定媒体类型：
 * 识别为剧集 → EPISODE（归入剧集库，带 tvShowTitle/S/E）；
 * 识别为电影 → MOVIE（归入电影库，清空剧集字段）。
 * 而不是沿用文件名解析结果——避免识别类型与库分类不一致。
 */
fun MediaEntity.withTmdbBinding(
    chosen: TmdbSearchResult,
    parsed: ParsedMediaInfo,
): MediaEntity = copy(
    tmdbId = chosen.tmdbId,
    matchedBy = "manual",
    mediaType = if (chosen.isTvShow) MediaType.EPISODE else MediaType.MOVIE,
    title = if (chosen.isTvShow) {
        "${chosen.title} S${"%02d".format(parsed.season)}E${"%02d".format(parsed.episode)}"
    } else {
        chosen.title
    },
    posterPath = chosen.posterPath,
    backdropPath = chosen.backdropPath,
    overview = chosen.overview,
    rating = chosen.rating,
    releaseYear = chosen.releaseYear,
    tvShowTitle = if (chosen.isTvShow) chosen.title else "",
    seasonNumber = if (chosen.isTvShow) parsed.season else 0,
    episodeNumber = if (chosen.isTvShow) parsed.episode else 0,
)
