package com.mytv.danmaku.dandan

import com.mytv.core.model.DanmakuAnimeBrief
import com.mytv.core.model.DanmakuEpisodeRef
import com.mytv.core.model.DanmakuItem
import com.mytv.core.model.DanmakuSource
import com.mytv.core.network.AppLog
import com.mytv.core.network.SimpleHttpClient
import org.json.JSONObject
import java.net.URLEncoder

/**
 * 弹弹 play 兼容弹幕源（design-openlist-115-v1.md §7.2）。
 *
 * 四步链路：
 * 1. POST /api/v2/match           -- 文件名自动匹配
 * 2. GET  /api/v2/search/anime     -- 关键字搜索作品
 * 3. GET  /api/v2/bangumi/{id}     -- 作品分集列表
 * 4. GET  /api/v2/comment/{epId}   -- 拉取弹幕
 *
 * 通过可配 baseUrl 支持官方 / 自建兼容服务（如 danmu_api）。
 */
class DandanDanmakuSource(
    private val baseUrl: String = DEFAULT_BASE_URL,
) : DanmakuSource {

    override suspend fun match(
        fileName: String,
        fileSize: Long,
        fileHash: String?,
        durationSec: Double?,
    ): List<DanmakuEpisodeRef> {
        val url = "$baseUrl/api/v2/match"
        val payload = JSONObject().apply {
            put("fileName", fileName)
            put("fileHash", fileHash ?: ZERO_HASH)
            put("fileSize", fileSize)
            put("videoDuration", durationSec?.toLong() ?: 0L)
            put("matchMode", "hashAndFileName")
        }.toString()

        val (code, json) = SimpleHttpClient.postJson(
            urlString = url,
            jsonBody = payload,
            timeoutMs = REQUEST_TIMEOUT_MS,
        )
        if (code !in 200..299 || json.isBlank()) return emptyList()

        return try {
            val root = JSONObject(json)
            val isMatched = root.optInt("isMatched", 0)
            if (isMatched == 0) return emptyList()

            val matches = root.optJSONArray("matches") ?: return emptyList()
            (0 until matches.length()).mapNotNull { i ->
                val obj = matches.getJSONObject(i)
                val episodeId = obj.optLong("episodeId", 0)
                if (episodeId == 0L) return@mapNotNull null
                DanmakuEpisodeRef(
                    episodeId = episodeId,
                    animeId = obj.optLong("animeId", 0).takeIf { it != 0L },
                    animeTitle = obj.optString("animeTitle", ""),
                    episodeTitle = obj.optString("episodeTitle", ""),
                    sourceLabel = "弹弹play",
                )
            }
        } catch (e: Exception) {
            AppLog.e("DandanDanmakuSource", "parse match failed", e)
            emptyList()
        }
    }

    override suspend fun searchAnime(keyword: String): List<DanmakuAnimeBrief> {
        if (keyword.isBlank()) return emptyList()
        val encoded = URLEncoder.encode(keyword, "UTF-8")
        val url = "$baseUrl/api/v2/search/anime?keyword=$encoded"
        val (code, json) = SimpleHttpClient.get(url, timeoutMs = REQUEST_TIMEOUT_MS)
        if (code !in 200..299 || json.isBlank()) return emptyList()

        return try {
            val root = JSONObject(json)
            val animes = root.optJSONArray("animes") ?: return emptyList()
            (0 until animes.length()).mapNotNull { i ->
                val obj = animes.getJSONObject(i)
                val animeId = obj.optLong("animeId", 0)
                if (animeId == 0L) return@mapNotNull null
                DanmakuAnimeBrief(
                    animeId = animeId,
                    title = obj.optString("animeTitle", ""),
                    type = obj.optString("type", ""),
                )
            }
        } catch (e: Exception) {
            AppLog.e("DandanDanmakuSource", "parse search failed", e)
            emptyList()
        }
    }

    override suspend fun listEpisodes(animeId: Long): List<DanmakuEpisodeRef> {
        val url = "$baseUrl/api/v2/bangumi/$animeId"
        val (code, json) = SimpleHttpClient.get(url, timeoutMs = REQUEST_TIMEOUT_MS)
        if (code !in 200..299 || json.isBlank()) return emptyList()

        return try {
            val root = JSONObject(json)
            val bangumi = root.optJSONObject("bangumi") ?: return emptyList()
            val animeTitle = bangumi.optString("animeTitle", "")
            val episodes = bangumi.optJSONArray("episodes") ?: return emptyList()
            (0 until episodes.length()).mapNotNull { i ->
                val obj = episodes.getJSONObject(i)
                val epId = obj.optLong("episodeId", 0)
                if (epId == 0L) return@mapNotNull null
                DanmakuEpisodeRef(
                    episodeId = epId,
                    animeId = animeId,
                    animeTitle = animeTitle,
                    episodeTitle = obj.optString("episodeTitle", ""),
                    sourceLabel = "弹弹play",
                )
            }
        } catch (e: Exception) {
            AppLog.e("DandanDanmakuSource", "parse episodes failed", e)
            emptyList()
        }
    }

    override suspend fun fetchComments(episodeId: Long): List<DanmakuItem> {
        val url = "$baseUrl/api/v2/comment/$episodeId?withRelated=true"
        val (code, json) = SimpleHttpClient.get(url, timeoutMs = REQUEST_TIMEOUT_MS)
        if (code !in 200..299 || json.isBlank()) return emptyList()

        return try {
            val root = JSONObject(json)
            val comments = root.optJSONArray("comments") ?: return emptyList()
            (0 until comments.length()).mapNotNull { i ->
                val obj = comments.getJSONObject(i)
                val pStr = obj.optString("p", "")
                val text = obj.optString("m", "")
                if (text.isBlank()) return@mapNotNull null

                // p = "time_seconds,type,color"
                val parts = pStr.split(",")
                if (parts.size < 3) return@mapNotNull null

                val timeSec = parts[0].toDoubleOrNull() ?: 0.0
                val type = parts[1].toIntOrNull() ?: 1
                val color = parts[2].toIntOrNull() ?: 0xFFFFFF

                DanmakuItem(
                    timeMs = (timeSec * 1000).toLong(),
                    text = text,
                    mode = type,
                    colorArgb = color or 0xFF000000.toInt(),
                )
            }
        } catch (e: Exception) {
            AppLog.e("DandanDanmakuSource", "parse comments failed", e)
            emptyList()
        }
    }

    companion object {
        const val DEFAULT_BASE_URL = "https://api.dandanplay.net"
        private const val REQUEST_TIMEOUT_MS = 60_000
        private const val ZERO_HASH = "00000000000000000000000000000000"
    }
}
