@file:OptIn(ExperimentalTvMaterial3Api::class)

package com.mytv.feature.player

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.mytv.core.designsystem.MyTvColors
import com.mytv.core.designsystem.FocusableListRow
import com.mytv.core.designsystem.SecondaryActionButton
import com.mytv.core.model.DanmakuAnimeBrief
import com.mytv.core.model.DanmakuEpisodeRef
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 弹幕手动搜索覆盖层（Phase 2.4）：
 * 左列搜索结果（作品），右列分集列表。
 * 剧集：选中作品后选分集再加载；电影（isEpisode=false）：没有剧集概念，
 * 选中作品后若只有单分集（正片）直接加载弹幕并关闭，多分集时仍列出供选择。
 */
@Composable
fun DanmakuSearchOverlay(
    controller: DanmakuController,
    initialKeyword: String,
    isEpisode: Boolean = true,
    onEpisodeSelected: (Long) -> Unit,
    onClose: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val searchButtonFocus = remember { FocusRequester() }
    val searchResults by controller.searchResults.collectAsState()
    val episodes by controller.episodes.collectAsState()
    var keyword by remember { mutableStateOf(initialKeyword) }
    var selectedAnime by remember { mutableStateOf<DanmakuAnimeBrief?>(null) }
    var isSearching by remember { mutableStateOf(false) }
    var searchAttempted by remember { mutableStateOf(false) }
    var isLoadingEpisodes by remember { mutableStateOf(false) }
    var episodeLoadAttempted by remember { mutableStateOf(false) }

    suspend fun runSearch() {
        val query = keyword.trim()
        if (query.isBlank() || isSearching) return
        selectedAnime = null
        episodeLoadAttempted = false
        searchAttempted = true
        isSearching = true
        try {
            controller.searchAnime(query)
        } finally {
            isSearching = false
        }
    }

    fun selectAnime(anime: DanmakuAnimeBrief) {
        selectedAnime = anime
        episodeLoadAttempted = true
        isLoadingEpisodes = true
        scope.launch {
            try {
                val eps = controller.listEpisodes(anime.animeId)
                // 电影：没有剧集概念，直接加载第一个弹幕源（通常为 bilibili 源，最全），跳过分集选择
                if (!isEpisode && eps.isNotEmpty()) {
                    onEpisodeSelected(eps.first().episodeId)
                    onClose()
                }
            } finally {
                isLoadingEpisodes = false
            }
        }
    }

    LaunchedEffect(Unit) {
        delay(350)
        searchButtonFocus.requestFocus()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.85f)),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.9f)
                .fillMaxHeight(0.9f)
                .background(MyTvColors.DrawerBg, RoundedCornerShape(12.dp))
                .border(1.dp, MyTvColors.ControlsBorder, RoundedCornerShape(12.dp))
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // 标题 + 关闭
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "搜索弹幕",
                    color = Color.White,
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.weight(1f),
                )
                SecondaryActionButton("关闭", onClick = onClose)
            }

            // 搜索栏
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                BasicTextField(
                    value = keyword,
                    onValueChange = { keyword = it },
                    textStyle = TextStyle(
                        color = Color.White,
                        fontSize = MaterialTheme.typography.bodyLarge.fontSize,
                    ),
                    cursorBrush = SolidColor(Color.White),
                    singleLine = true,
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                        imeAction = androidx.compose.ui.text.input.ImeAction.Search
                    ),
                    keyboardActions = androidx.compose.foundation.text.KeyboardActions(
                        onSearch = { if (keyword.isNotBlank()) scope.launch { runSearch() } }
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .background(MyTvColors.SeekTrack, RoundedCornerShape(8.dp))
                        .border(1.dp, MyTvColors.ControlsBorder, RoundedCornerShape(8.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                )
                SecondaryActionButton(
                    text = if (isSearching) "搜索中…" else "搜索",
                    onClick = { scope.launch { runSearch() } },
                    modifier = Modifier.focusRequester(searchButtonFocus),
                    enabled = keyword.isNotBlank(),
                )
            }

            // 双列：搜索结果 | 分集列表
            Row(
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                // 左列：作品搜索结果
                Column(modifier = Modifier.weight(1f)) {
                    Text("作品", color = MyTvColors.TextMuted, style = MaterialTheme.typography.labelMedium)
                    Spacer(Modifier.height(8.dp))
                    when {
                        isSearching -> SearchHint("搜索中… 首次请求可能需要约 15 秒")
                        !searchAttempted -> SearchHint("按“搜索”查找作品")
                        searchAttempted && searchResults.isEmpty() -> {
                            SearchHint("未找到结果，请缩短关键词后重试")
                        }
                        else -> LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            items(searchResults, key = { it.animeId }) { anime ->
                                SearchResultRow(
                                    anime = anime,
                                    isSelected = selectedAnime?.animeId == anime.animeId,
                                    onClick = { selectAnime(anime) },
                                )
                            }
                        }
                    }
                }

                // 右列：分集列表
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        if (isEpisode) "分集" else "弹幕",
                        color = MyTvColors.TextMuted,
                        style = MaterialTheme.typography.labelMedium,
                    )
                    Spacer(Modifier.height(8.dp))
                    if (isLoadingEpisodes) {
                        SearchHint("正在加载分集…")
                    } else if (episodes.isEmpty()) {
                        Text(
                            when {
                                selectedAnime == null -> "← 选择作品"
                                episodeLoadAttempted && !isEpisode -> "该作品暂无弹幕"
                                episodeLoadAttempted -> "该作品暂无分集"
                                else -> "← 选择作品"
                            },
                            color = MyTvColors.TextMuted,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(16.dp),
                        )
                    } else {
                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            items(episodes) { ep ->
                                EpisodeRow(
                                    episode = ep,
                                    onClick = {
                                        onEpisodeSelected(ep.episodeId)
                                        onClose()
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchResultRow(
    anime: DanmakuAnimeBrief,
    isSelected: Boolean,
    onClick: () -> Unit,
) {
    FocusableListRow(
        onClick = onClick,
        modifier = Modifier
            .background(
                if (isSelected) MyTvColors.Surface2 else MyTvColors.Surface,
                RoundedCornerShape(8.dp),
            )
            .then(
                if (isSelected) {
                    Modifier.border(1.dp, MyTvColors.Accent, RoundedCornerShape(8.dp))
                } else {
                    Modifier
                },
            )
    ) {
        Column {
            Text(anime.title, color = Color.White, style = MaterialTheme.typography.bodyMedium)
            if (anime.type.isNotBlank()) {
                Text(anime.type, color = MyTvColors.TextMuted, style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

@Composable
private fun EpisodeRow(
    episode: DanmakuEpisodeRef,
    onClick: () -> Unit,
) {
    FocusableListRow(
        onClick = onClick,
        modifier = Modifier.background(MyTvColors.Surface, RoundedCornerShape(8.dp)),
    ) {
        Text(
            episode.episodeTitle.ifBlank { "第${episode.episodeId}集" },
            color = Color.White,
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}

@Composable
private fun SearchHint(text: String) {
    Text(
        text = text,
        color = MyTvColors.TextMuted,
        style = MaterialTheme.typography.bodyMedium,
        modifier = Modifier.padding(16.dp),
    )
}
