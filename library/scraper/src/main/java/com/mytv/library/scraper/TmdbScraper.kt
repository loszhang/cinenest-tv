package com.mytv.library.scraper

import com.mytv.core.network.AppLog
import com.mytv.core.network.SimpleHttpClient
import kotlinx.coroutines.delay
import org.json.JSONObject
import java.net.URLEncoder

data class TmdbSearchResult(
    val tmdbId: Int,
    val title: String,
    val originalTitle: String,
    val posterPath: String,
    val backdropPath: String,
    val overview: String,
    val rating: Double,
    val releaseYear: String,
    val isTvShow: Boolean,
    val genres: List<String> = emptyList(),
    val runtimeMin: Int = 0,
)

/** 分集详情（剧名 / 分集简介 / 剧照 / 首播日期）。 */
data class TmdbEpisodeDetails(
    val name: String = "",
    val overview: String = "",
    val stillPath: String = "",
    val airDate: String = "",
)

class TmdbScraper(
    private val apiKey: String = ""
) {
    private val baseUrl = "https://api.themoviedb.org/3"

    /**
     * 带 429 退避重试的 GET：TMDB 免费 key 有限流，并发/高频下会返回 429，
     * 退避重试最多 3 次（1s/2s/3s），避免把限流当成“搜索无结果”。
     */
    private suspend fun getWithRetry(url: String, tag: String): Pair<Int, String> {
        for (attempt in 1..3) {
            val (code, body) = SimpleHttpClient.get(url)
            if (code == 429 && attempt < 3) {
                delay(1000L * attempt)
                continue
            }
            if (code == 429) {
                AppLog.e("TmdbScraper", "TMDB 429 rate limited after $attempt tries: $tag")
            }
            return Pair(code, body)
        }
        return Pair(429, "")
    }

    suspend fun searchMovie(title: String, year: String = ""): List<TmdbSearchResult> {
        if (apiKey.isBlank()) return emptyList()

        val encodedTitle = URLEncoder.encode(title, "UTF-8")
        val baseQuery = "$baseUrl/search/movie?api_key=$apiKey&query=$encodedTitle&language=zh-CN"
        val url = if (year.isNotBlank()) "$baseQuery&primary_release_year=$year" else baseQuery

        val (code, responseJson) = getWithRetry(url, "movie:$title")
        if (code !in 200..299 || responseJson.isBlank()) return emptyList()
        val results = parseSearchResults(responseJson, isTvShow = false)
        // 文件名年份可能是压制/发布年份而非上映年份（如“邪恶愿望2023”实际 2024 上映）：
        // 带年份硬过滤无结果时，回退不带年份再搜一次，避免整批匹配失败。
        if (results.isEmpty() && year.isNotBlank()) {
            val (code2, responseJson2) = getWithRetry(baseQuery, "movie:$title")
            if (code2 in 200..299 && responseJson2.isNotBlank()) {
                return parseSearchResults(responseJson2, isTvShow = false)
            }
        }
        return results
    }

    suspend fun searchTvShow(title: String): List<TmdbSearchResult> {
        if (apiKey.isBlank()) return emptyList()

        val encodedTitle = URLEncoder.encode(title, "UTF-8")
        val url = "$baseUrl/search/tv?api_key=$apiKey&query=$encodedTitle&language=zh-CN"
        val (code, responseJson) = getWithRetry(url, "tv:$title")
        if (code !in 200..299 || responseJson.isBlank()) return emptyList()
        return parseSearchResults(responseJson, isTvShow = true)
    }

    /** 获取电影详情（简介 / 评分 / 时长 / 年份 / 海报）。 */
    suspend fun getMovieDetail(tmdbId: Int): TmdbSearchResult? {
        if (apiKey.isBlank()) return null
        val url = "$baseUrl/movie/$tmdbId?api_key=$apiKey&language=zh-CN"
        val (code, json) = getWithRetry(url, "detail")
        if (code !in 200..299 || json.isBlank()) return null
        return parseDetail(json, isTvShow = false)
    }

    /** 获取剧集详情。 */
    suspend fun getTvShowDetail(tmdbId: Int): TmdbSearchResult? {
        if (apiKey.isBlank()) return null
        val url = "$baseUrl/tv/$tmdbId?api_key=$apiKey&language=zh-CN"
        val (code, json) = getWithRetry(url, "detail")
        if (code !in 200..299 || json.isBlank()) return null
        return parseDetail(json, isTvShow = true)
    }

    /** 获取分集详情（分集简介 / 剧照 / 首播日期）。 */
    suspend fun getEpisodeDetails(tmdbId: Int, season: Int, episode: Int): TmdbEpisodeDetails? {
        if (apiKey.isBlank() || season <= 0 || episode <= 0) return null
        val url = "$baseUrl/tv/$tmdbId/season/$season/episode/$episode?api_key=$apiKey&language=zh-CN"
        val (code, json) = getWithRetry(url, "detail")
        if (code !in 200..299 || json.isBlank()) return null
        return try {
            val obj = JSONObject(json)
            TmdbEpisodeDetails(
                name = obj.optString("name", ""),
                overview = obj.optString("overview", ""),
                stillPath = obj.optString("still_path", ""),
                airDate = obj.optString("air_date", ""),
            )
        } catch (_: Exception) {
            null
        }
    }

    private fun parseDetail(jsonStr: String, isTvShow: Boolean): TmdbSearchResult? {
        return try {
            val obj = JSONObject(jsonStr)
            val title = if (isTvShow) obj.optString("name") else obj.optString("title")
            val originalTitle = if (isTvShow) obj.optString("original_name") else obj.optString("original_title")
            val posterPath = obj.optString("poster_path", "")
            val backdropPath = obj.optString("backdrop_path", "")
            val overview = obj.optString("overview", "")
            val rating = obj.optDouble("vote_average", 0.0)
            val releaseDate = if (isTvShow) obj.optString("first_air_date") else obj.optString("release_date")
            val releaseYear = if (releaseDate.length >= 4) releaseDate.substring(0, 4) else ""
            // 类型 + 时长（详情接口才有）
            val genres = mutableListOf<String>()
            val genresArray = obj.optJSONArray("genres")
            if (genresArray != null) {
                for (i in 0 until genresArray.length()) {
                    val g = genresArray.getJSONObject(i).optString("name", "")
                    if (g.isNotBlank()) genres.add(g)
                }
            }
            val runtimeMin = if (isTvShow) {
                obj.optJSONArray("episode_run_time")?.optInt(0, 0) ?: 0
            } else {
                obj.optInt("runtime", 0)
            }
            TmdbSearchResult(
                tmdbId = obj.optInt("id"),
                title = title,
                originalTitle = originalTitle,
                posterPath = if (posterPath.isNotBlank()) "https://image.tmdb.org/t/p/w500$posterPath" else "",
                backdropPath = if (backdropPath.isNotBlank()) "https://image.tmdb.org/t/p/w1280$backdropPath" else "",
                overview = overview,
                rating = rating,
                releaseYear = releaseYear,
                isTvShow = isTvShow,
                genres = genres,
                runtimeMin = runtimeMin,
            )
        } catch (e: Exception) {
            AppLog.e("TmdbScraper", "parse details failed", e)
            null
        }
    }

    private fun parseSearchResults(jsonStr: String, isTvShow: Boolean): List<TmdbSearchResult> {
        val results = mutableListOf<TmdbSearchResult>()
        try {
            val root = JSONObject(jsonStr)
            val array = root.optJSONArray("results")
            if (array != null) {
                for (i in 0 until array.length()) {
                    val obj = array.getJSONObject(i)
                    val id = obj.optInt("id")
                    val title = if (isTvShow) obj.optString("name") else obj.optString("title")
                    val originalTitle = if (isTvShow) obj.optString("original_name") else obj.optString("original_title")
                    val posterPath = obj.optString("poster_path", "")
                    val backdropPath = obj.optString("backdrop_path", "")
                    val overview = obj.optString("overview", "")
                    val rating = obj.optDouble("vote_average", 0.0)
                    val releaseDate = if (isTvShow) obj.optString("first_air_date") else obj.optString("release_date")
                    val releaseYear = if (releaseDate.length >= 4) releaseDate.substring(0, 4) else ""

                    results.add(
                        TmdbSearchResult(
                            tmdbId = id,
                            title = title,
                            originalTitle = originalTitle,
                            posterPath = "https://image.tmdb.org/t/p/w500$posterPath",
                            backdropPath = "https://image.tmdb.org/t/p/w1280$backdropPath",
                            overview = overview,
                            rating = rating,
                            releaseYear = releaseYear,
                            isTvShow = isTvShow
                        )
                    )
                }
            }
        } catch (e: Exception) {
            AppLog.e("TmdbScraper", "parse search results failed", e)
        }
        return results
    }
}
