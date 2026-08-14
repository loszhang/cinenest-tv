package com.mytv.feature.library

import com.mytv.library.scraper.TmdbSearchResult

/**
 * TMDB 搜索结果选择器：TMDB 的 /search 接口按热度（popularity）排序，不是按名称匹配度排序，
 * 直接取第一条会把「胭脂」错配成更热门的「胭脂债」。
 * 本选择器按「标题归一化匹配度」评分选最佳：完全相等 > 开头匹配 > 包含；年份一致额外加分；
 * 低于门槛（默认 2）视为无匹配（宁可失败留给手动绑定，不做低置信度自动匹配）。
 */
object TmdbMatchPicker {

    /** 标题归一化：小写 + 去括号内/尾部年份 + 去空格/分隔符/括号。 */
    fun normalize(title: String): String =
        title.lowercase()
            .replace(Regex("[（(]\\d{4}[)）]"), "")
            .replace(Regex("\\d{4}\\s*$"), "")
            .replace(Regex("[\\s._\\-·:：'\"（）()\\[\\]【】]+"), "")

    /**
     * 匹配度评分 0~5：
     * 4 = 标题与查询完全相等（中英文名任一）
     * 3 = 标题以查询开头（如 胭脂债 startsWith 胭脂）
     * 2 = 查询以标题开头且标题 >= 2 字（如 市长先生 被 市长先生 第3季... 查询包含），或标题包含查询
     * 0 = 无关
     * 年份一致再 +1。
     */
    fun matchScore(result: TmdbSearchResult, query: String, year: String): Int {
        val q = normalize(query)
        if (q.isBlank()) return 0
        val titles = listOf(result.title, result.originalTitle).map { normalize(it) }
        var score = titles.maxOf { t ->
            when {
                t == q -> 4
                t.startsWith(q) -> 3
                q.startsWith(t) && t.length >= 2 -> 2
                t.contains(q) -> 2
                else -> 0
            }
        }
        if (year.isNotBlank() && result.releaseYear == year) score += 1
        return score
    }

    /** 从搜索结果中选评分最高者；低于 minScore 视为无匹配（返回 null）。 */
    fun pickBest(
        results: List<TmdbSearchResult>,
        query: String,
        year: String = "",
        minScore: Int = 2,
    ): TmdbSearchResult? {
        var best: TmdbSearchResult? = null
        var bestScore = -1
        for (r in results) {
            val s = matchScore(r, query, year)
            if (s > bestScore) {
                bestScore = s
                best = r
            }
        }
        return if (bestScore >= minScore) best else null
    }
}
