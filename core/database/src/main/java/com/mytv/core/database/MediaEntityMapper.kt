package com.mytv.core.database

import com.mytv.core.model.MediaItem

/** MediaEntity -> MediaItem 映射。 */
fun MediaEntity.toMediaItem(): MediaItem = MediaItem(
    id = id,
    title = title,
    originalTitle = originalTitle,
    mediaType = mediaType,
    tmdbId = tmdbId,
    posterPath = posterPath,
    backdropPath = backdropPath,
    overview = overview,
    rating = rating,
    releaseYear = releaseYear,
    tvShowTitle = tvShowTitle,
    seasonNumber = seasonNumber,
    episodeNumber = episodeNumber,
    playPath = playPath,
    lastPlayPositionMs = lastPlayPositionMs,
    durationMs = durationMs,
    updatedAt = updatedAt,
)
