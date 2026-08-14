package com.mytv.feature.library

import com.mytv.core.database.MediaEntity
import com.mytv.core.model.MediaType
import com.mytv.library.scraper.FilenameParser
import com.mytv.library.scraper.ParsedMediaInfo
import com.mytv.library.scraper.TmdbSearchResult

/**
 * 同目录级联匹配（ui-ia-v1.md §4.9 绑定行为）。
 * 用户在 TmdbManualMatch 确认剧集结果后：同一父目录下、同剧名归一化一致的未识别文件，
 * 能解析出 SxxExx 的一起写入同一 tmdbId / 剧名 / 元数据；解析不出集序的计入跳过。
 */
object MediaCascadeMatcher {

    /**
     * 计算要 upsert 的更新实体列表。
     * @return Pair(updates, skipped)——skipped = 同剧但解析不出集序的文件数。
     */
    fun buildUpdates(
        chosen: TmdbSearchResult,
        current: MediaEntity,
        parsed: ParsedMediaInfo,
        allUnmatched: List<MediaEntity>,
    ): Pair<List<MediaEntity>, Int> {
        // 电影结果不级联
        if (!chosen.isTvShow) return Pair(emptyList(), 0)
        if (current.playPath.isBlank()) return Pair(emptyList(), 0)

        val parentDir = current.playPath.substringBeforeLast('/')
        val hasParent = parentDir.isNotBlank() && parentDir != current.playPath
        val currentKey = normalizeKey(parsed.cleanTitle)
        if (!hasParent || currentKey.isBlank()) return Pair(emptyList(), 0)

        val prefix = "$parentDir/"
        val updates = mutableListOf<MediaEntity>()
        var skipped = 0
        for (sib in allUnmatched) {
            if (sib.id == current.id || !sib.playPath.startsWith(prefix)) continue
            // 用原始文件名解析剧名：已绑条目的 title 是绑定剧名（可能绑错），不可靠
            val siblingParsed = FilenameParser.parse(
                sib.playPath.substringAfterLast('/').ifBlank { sib.title },
            )
            // 同目录不同剧：不触碰
            if (normalizeKey(siblingParsed.cleanTitle) != currentKey) continue
            if (siblingParsed.isTvShow && siblingParsed.season > 0 && siblingParsed.episode > 0) {
                updates += sib.copy(
                    mediaType = MediaType.EPISODE,
                    tmdbId = chosen.tmdbId,
                    title = "${chosen.title} S${"%02d".format(siblingParsed.season)}E${"%02d".format(siblingParsed.episode)}",
                    posterPath = chosen.posterPath,
                    backdropPath = chosen.backdropPath,
                    overview = chosen.overview,
                    rating = chosen.rating,
                    releaseYear = chosen.releaseYear,
                    tvShowTitle = chosen.title,
                    seasonNumber = siblingParsed.season,
                    episodeNumber = siblingParsed.episode,
                )
            } else {
                skipped++
            }
        }
        return Pair(updates, skipped)
    }

    /** 级联结果统计：matched=新绑定，reassigned=改绑（已绑错），corrected=集序修正（已同 tmdbId 但季/集号缺失或错误），skipped=同剧但解析不出集序。 */
    data class CascadeStats(val matched: Int, val reassigned: Int, val corrected: Int, val skipped: Int) {
        val total: Int get() = matched + reassigned + corrected
    }

    /**
     * 带改绑的同目录级联：传入**同目录全部**条目（不限 tmdbId）。
     * 同剧名归一化一致的兄弟：
     *  - 未匹配（tmdbId=0）→ 绑定 chosen（matched）
     *  - 已绑但 tmdbId != chosen.tmdbId → 重新绑定为 chosen（reassigned，用于改绑场景）
     *  - 已绑且 tmdbId == chosen.tmdbId → 跳过（已正确）
     *  - 解析不出集序 → skipped
     */
    fun buildUpdatesWithReassign(
        chosen: TmdbSearchResult,
        current: MediaEntity,
        parsed: ParsedMediaInfo,
        allSiblings: List<MediaEntity>,
    ): Pair<List<MediaEntity>, CascadeStats> {
        if (!chosen.isTvShow) return Pair(emptyList(), CascadeStats(0, 0, 0, 0))
        if (current.playPath.isBlank()) return Pair(emptyList(), CascadeStats(0, 0, 0, 0))

        val parentDir = current.playPath.substringBeforeLast('/')
        val hasParent = parentDir.isNotBlank() && parentDir != current.playPath
        val currentKey = normalizeKey(parsed.cleanTitle)
        if (!hasParent || currentKey.isBlank()) return Pair(emptyList(), CascadeStats(0, 0, 0, 0))

        val prefix = "$parentDir/"
        val updates = mutableListOf<MediaEntity>()
        var matched = 0
        var reassigned = 0
        var corrected = 0
        var skipped = 0
        for (sib in allSiblings) {
            if (sib.id == current.id || !sib.playPath.startsWith(prefix)) continue
            // 用原始文件名解析剧名：已绑条目的 title 是绑定剧名（可能绑错），不可靠
            val siblingParsed = FilenameParser.parse(
                sib.playPath.substringAfterLast('/').ifBlank { sib.title },
            )
            // 同目录不同剧：不触碰
            if (normalizeKey(siblingParsed.cleanTitle) != currentKey) continue
            if (!(siblingParsed.isTvShow && siblingParsed.season > 0 && siblingParsed.episode > 0)) {
                skipped++
                continue
            }
            // 已同 tmdbId 且季/集号与解析一致：已正确，不动
            if (sib.tmdbId == chosen.tmdbId &&
                sib.seasonNumber == siblingParsed.season &&
                sib.episodeNumber == siblingParsed.episode
            ) continue
            // 已同 tmdbId 但季/集号缺失或错误（如旧解析的 EPxx 存成 S0E0）：修正集序
            if (sib.tmdbId == chosen.tmdbId) corrected++
            else if (sib.tmdbId > 0) reassigned++
            else matched++
            updates += sib.copy(
                mediaType = MediaType.EPISODE,
                tmdbId = chosen.tmdbId,
                title = "${chosen.title} S${ "%02d".format(siblingParsed.season) }E${ "%02d".format(siblingParsed.episode) }",
                posterPath = chosen.posterPath,
                backdropPath = chosen.backdropPath,
                overview = chosen.overview,
                rating = chosen.rating,
                releaseYear = chosen.releaseYear,
                tvShowTitle = chosen.title,
                seasonNumber = siblingParsed.season,
                episodeNumber = siblingParsed.episode,
            )
        }
        return Pair(updates, CascadeStats(matched, reassigned, corrected, skipped))
    }

    /** 归一化标题用于同剧比较（忽略大小写/空白/点/下划线）。 */
    private fun normalizeKey(title: String): String =
        title.lowercase().replace(Regex("[._\\s]+"), "")
}
