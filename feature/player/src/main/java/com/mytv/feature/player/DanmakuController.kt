package com.mytv.feature.player

import com.mytv.core.model.DanmakuAnimeBrief
import com.mytv.core.model.DanmakuEpisodeRef
import com.mytv.core.model.DanmakuItem
import com.mytv.core.model.DanmakuLoadState
import com.mytv.danmaku.dandan.DandanDanmakuSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

/**
 * 弹幕控制器：管理自动匹配 / 搜索 / 加载弹幕列表的状态。
 * 设计链路：match -> fetchComments（§7.4）；手动：searchAnime -> listEpisodes -> fetchComments。
 */
class DanmakuController {

    private val _loadState = MutableStateFlow<DanmakuLoadState>(DanmakuLoadState.Idle)
    val loadState: StateFlow<DanmakuLoadState> = _loadState.asStateFlow()

    private val _items = MutableStateFlow<List<DanmakuItem>>(emptyList())
    val items: StateFlow<List<DanmakuItem>> = _items.asStateFlow()

    private val _searchResults = MutableStateFlow<List<DanmakuAnimeBrief>>(emptyList())
    val searchResults: StateFlow<List<DanmakuAnimeBrief>> = _searchResults.asStateFlow()

    private val _episodes = MutableStateFlow<List<DanmakuEpisodeRef>>(emptyList())
    val episodes: StateFlow<List<DanmakuEpisodeRef>> = _episodes.asStateFlow()

    private var source: DandanDanmakuSource = DandanDanmakuSource()

    fun configure(baseUrl: String) {
        source = DandanDanmakuSource(baseUrl)
    }

    /** 自动匹配（按文件名）。不阻塞起播--失败静默降级。 */
    suspend fun autoMatch(fileName: String) {
        _loadState.value = DanmakuLoadState.Matching
        val refs = withContext(Dispatchers.IO) {
            source.match(fileName, 0L, null, null)
        }
        if (refs.isEmpty()) {
            _loadState.value = DanmakuLoadState.Empty
            return
        }
        val best = refs.first()
        loadComments(best.episodeId)
    }

    /** 手动搜索作品。 */
    suspend fun searchAnime(keyword: String): List<DanmakuAnimeBrief> {
        _episodes.value = emptyList()
        val results = withContext(Dispatchers.IO) {
            source.searchAnime(keyword)
        }
        _searchResults.value = results
        return results
    }

    /** 列出某作品的分集。 */
    suspend fun listEpisodes(animeId: Long): List<DanmakuEpisodeRef> {
        _episodes.value = emptyList()
        val results = withContext(Dispatchers.IO) {
            source.listEpisodes(animeId)
        }
        _episodes.value = results
        return results
    }

    /** 手动加载指定 episodeId 的弹幕。 */
    suspend fun loadComments(episodeId: Long) {
        _loadState.value = DanmakuLoadState.LoadingComments
        val items = withContext(Dispatchers.IO) {
            source.fetchComments(episodeId)
        }
        if (items.isEmpty()) {
            _loadState.value = DanmakuLoadState.Empty
        } else {
            _items.value = items.sortedBy { it.timeMs }
            _loadState.value = DanmakuLoadState.Ready(items.size)
        }
    }

    fun reset() {
        _loadState.value = DanmakuLoadState.Idle
        _items.value = emptyList()
        _searchResults.value = emptyList()
        _episodes.value = emptyList()
    }
}
