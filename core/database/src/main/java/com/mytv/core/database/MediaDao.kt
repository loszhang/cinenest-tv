package com.mytv.core.database

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.mytv.core.model.MediaType
import kotlinx.coroutines.flow.Flow

@Dao
interface MediaDao {

    @Upsert
    suspend fun upsert(item: MediaEntity)

    @Upsert
    suspend fun upsertAll(items: List<MediaEntity>)

    @Query("SELECT * FROM media_items ORDER BY updatedAt DESC")
    fun getAll(): Flow<List<MediaEntity>>

    @Query("SELECT * FROM media_items WHERE mediaType = :type ORDER BY updatedAt DESC")
    fun getByType(type: MediaType): Flow<List<MediaEntity>>

    @Query("SELECT * FROM media_items WHERE id = :id")
    suspend fun getById(id: String): MediaEntity?

    @Query("SELECT * FROM media_items WHERE tmdbId = :tmdbId LIMIT 1")
    suspend fun getByTmdbId(tmdbId: Int): MediaEntity?

    @Query("SELECT * FROM media_items WHERE lastPlayPositionMs > 0 ORDER BY updatedAt DESC")
    fun getContinueWatching(): Flow<List<MediaEntity>>

    @Query("UPDATE media_items SET lastPlayPositionMs = :positionMs, durationMs = :durationMs, updatedAt = :updatedAt WHERE id = :id")
    suspend fun updatePlayPosition(id: String, positionMs: Long, durationMs: Long, updatedAt: Long = System.currentTimeMillis())

    @Query("SELECT COUNT(*) FROM media_items WHERE tmdbId = 0")
    fun getUnmatchedCount(): Flow<Int>

    @Query("SELECT * FROM media_items WHERE tmdbId = 0 ORDER BY updatedAt DESC")
    fun getUnmatched(): Flow<List<MediaEntity>>

    @Query("SELECT * FROM media_items WHERE tmdbId = 0")
    suspend fun getAllUnmatchedSync(): List<MediaEntity>

    @Query("SELECT playPath FROM media_items WHERE tmdbId > 0")
    suspend fun getMatchedPlayPaths(): List<String>

    @Query("SELECT playPath FROM media_items WHERE tmdbId > 0 AND matchedBy = 'manual'")
    suspend fun getManualMatchedPlayPaths(): List<String>

    @Query("SELECT playPath FROM media_items")
    suspend fun getAllPlayPaths(): List<String>

    @Query("DELETE FROM media_items WHERE playPath IN (:paths)")
    suspend fun deleteByPaths(paths: List<String>)

    @Query("SELECT * FROM media_items WHERE playPath LIKE :prefix")
    suspend fun getByPlayPathPrefix(prefix: String): List<MediaEntity>

    @Query("SELECT * FROM media_items WHERE mediaType = 'EPISODE' AND (tvShowTitle IN (:tvShowTitles) OR (:tmdbId > 0 AND tmdbId = :tmdbId)) ORDER BY seasonNumber ASC, episodeNumber ASC")
    fun getEpisodesByShow(tvShowTitles: List<String>, tmdbId: Int): Flow<List<MediaEntity>>

    @Query("SELECT * FROM media_items WHERE mediaType = 'EPISODE' AND (tvShowTitle IN (:tvShowTitles) OR (:tmdbId > 0 AND tmdbId = :tmdbId)) AND ((seasonNumber = :season AND episodeNumber > :episode) OR seasonNumber > :season) ORDER BY seasonNumber ASC, episodeNumber ASC LIMIT 1")
    fun getNextEpisode(tvShowTitles: List<String>, tmdbId: Int, season: Int, episode: Int): Flow<MediaEntity?>

    @Query("DELETE FROM media_items")
    suspend fun deleteAll()
}
