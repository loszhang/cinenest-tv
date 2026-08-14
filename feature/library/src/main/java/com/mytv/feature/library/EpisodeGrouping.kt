package com.mytv.feature.library

import com.mytv.core.database.MediaEntity

private val episodeSuffix = Regex("\\s+S\\d{1,2}E\\d{1,3}.*$", RegexOption.IGNORE_CASE)

/** 剧集归一化键：优先 tvShowTitle；兼容旧数据只有 "剧名 S01E01" 形式的 title。 */
internal fun episodeGroupKey(e: MediaEntity): String {
    val raw = e.tvShowTitle.ifBlank { e.title.replace(episodeSuffix, "").trim() }
    return raw.lowercase().replace(Regex("[._\\s]+"), "")
}

/**
 * 把平铺的剧集实体按剧聚合（ui-ia-v1.md §4.x 剧集库聚合）：
 * 同一部剧（归一化剧名一致，含跨季）合并为一个代表条目，避免一集一张卡平铺。
 * @return 每个条目 + 该剧总集数；代表实体选元数据最全（已匹配且有海报）且集序最小的那一集，
 *         其 title 显示为纯剧名（供卡片与详情页标题使用，不再带 SxxExx）。
 */
fun groupEpisodes(entities: List<MediaEntity>): List<Pair<MediaEntity, Int>> {
    val groups = LinkedHashMap<String, MutableList<MediaEntity>>()
    for (e in entities) {
        val key = episodeGroupKey(e)
        if (key.isBlank()) continue
        groups.getOrPut(key) { mutableListOf() }.add(e)
    }
    return groups.values.map { group ->
        val representative = group.sortedWith(
            compareByDescending<MediaEntity> { it.tmdbId > 0 && it.posterPath.isNotBlank() }
                .thenBy { it.seasonNumber }
                .thenBy { it.episodeNumber },
        ).first()
        val showTitle = representative.tvShowTitle
            .ifBlank { representative.title.replace(episodeSuffix, "").trim() }
        Pair(representative.copy(title = showTitle), group.size)
    }
}
