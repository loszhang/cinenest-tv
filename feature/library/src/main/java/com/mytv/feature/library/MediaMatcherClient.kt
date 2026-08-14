package com.mytv.feature.library

import com.mytv.core.network.SimpleHttpClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * MediaMatcher 刮削服务客户端：把网盘原始路径发给服务端，
 * 由服务端（正则 / 后续 AI 模型）解析并返回 TMDB 匹配结果。
 *
 * App 端不做任何标题清洗或候选链--把完整路径交给服务端，
 * 利用路径层级（分类目录 / 剧名目录 / 文件名）综合识别。
 */
class MediaMatcherClient {

    /**
     * 批量匹配：POST /api/batch_match，返回 name -> MatchResult 映射。
     * 服务端不可达或返回异常时返回空 Map（调用方回退本地匹配）。
     */
    suspend fun batchMatch(
        baseUrl: String,
        names: List<String>,
        batchSize: Int = DEFAULT_BATCH_SIZE,
        timeoutMs: Int = DEFAULT_TIMEOUT_MS,
        onBatchComplete: (suspend (completed: Int, total: Int) -> Unit)? = null,
        shouldCancel: (() -> Boolean)? = null,
    ): Map<String, MatchResult> = withContext(Dispatchers.IO) {
        if (baseUrl.isBlank() || names.isEmpty()) return@withContext emptyMap()
        val url = appendApiPath(baseUrl, "api/batch_match")
        val result = mutableMapOf<String, MatchResult>()
        val batches = names.chunked(batchSize.coerceIn(1, MAX_BATCH_SIZE))
        var completed = 0
        batches.forEach { batch ->
            if (shouldCancel?.invoke() == true) return@withContext result
            val body = JSONObject().put("names", JSONArray(batch)).toString()
            try {
                val (code, resp) = SimpleHttpClient.postJson(
                    url, body,
                    headers = mapOf("Content-Type" to "application/json"),
                    timeoutMs = timeoutMs,
                    // batch_match 不是幂等安全的重试操作：客户端超时后服务端可能仍在处理，
                    // 重试会造成重复 TMDB 请求和重复批处理。
                    maxAttempts = 1,
                )
                if (code !in 200..299) {
                    completed += batch.size
                    onBatchComplete?.invoke(completed, names.size)
                    return@forEach
                }
                val json = JSONObject(resp)
                val results = json.optJSONArray("results")
                if (results == null) {
                    completed += batch.size
                    onBatchComplete?.invoke(completed, names.size)
                    return@forEach
                }
                for (i in 0 until results.length()) {
                    val item = results.optJSONObject(i) ?: continue
                    val name = item.optString("name")
                    val success = item.optBoolean("success", false)
                    val parsed = item.optJSONObject("parsed")
                    val best = item.optJSONObject("best_match")
                    if (name.isNotBlank() && success && best != null) {
                        val tmdbId = best.optInt("tmdb_id", 0)
                        if (tmdbId > 0) {
                            result[name] = MatchResult(
                                tmdbId = tmdbId,
                                title = best.optString("title", ""),
                                originalTitle = best.optString("original_title", ""),
                                year = best.optString("year", ""),
                                overview = best.optString("overview", ""),
                                posterPath = best.optString("poster_path", ""),
                                backdropPath = best.optString("backdrop_path", ""),
                                rating = best.optDouble("rating", 0.0),
                                score = best.optDouble("score", 0.0),
                                confidence = best.optString("confidence", ""),
                                isTv = parsed?.optBoolean("is_tv", false)
                                    ?: (parsed?.optString("type_hint") == "tv"),
                                season = parsed?.optInt("season", 0) ?: 0,
                            )
                        }
                    }
                }
            } catch (_: Exception) {
                // 网络异常/JSON 解析失败：跳过本批，调用方回退本地匹配
            }
            completed += batch.size
            onBatchComplete?.invoke(completed, names.size)
        }
        result
    }

    /** 单条匹配结果（映射自服务端 best_match + parsed）。 */
    data class MatchResult(
        val tmdbId: Int,
        val title: String,
        val originalTitle: String,
        val year: String,
        val overview: String,
        val posterPath: String,
        val backdropPath: String,
        val rating: Double,
        val score: Double,
        val confidence: String,
        val isTv: Boolean,
        val season: Int,
    )

    companion object {
        /** 在查询参数（如 ?token=）之前追加 API 路径。 */
        internal fun appendApiPath(baseUrl: String, path: String): String {
            val normalized = baseUrl.trim()
            val base = normalized.substringBefore('?').trimEnd('/')
            val query = normalized.substringAfter('?', "")
            return "$base/${path.trimStart('/')}" + if (query.isBlank()) "" else "?$query"
        }

        private const val DEFAULT_BATCH_SIZE = 10
        // 服务端单条未命中缓存可能耗时 5~15 秒；10 条一批预留充足余量。
        private const val DEFAULT_TIMEOUT_MS = 180_000
        private const val MAX_BATCH_SIZE = 25
    }
}
