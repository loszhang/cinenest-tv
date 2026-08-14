package com.mytv.core.database

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.mytv.core.model.MediaType

@Entity(tableName = "media_items")
data class MediaEntity(
    @PrimaryKey val id: String,
    val title: String,
    val originalTitle: String = "",
    val mediaType: MediaType,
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
    /** 匹配来源："auto"=扫描自动刮削，"manual"=用户手动绑定，空=未匹配。强制重扫时保护 manual。 */
    val matchedBy: String = "",
)
