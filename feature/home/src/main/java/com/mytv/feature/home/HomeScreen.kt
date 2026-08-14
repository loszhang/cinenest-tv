@file:OptIn(ExperimentalTvMaterial3Api::class)

package com.mytv.feature.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.mytv.core.designsystem.AsyncPoster
import com.mytv.core.designsystem.FocusableCard
import com.mytv.core.designsystem.HeaderRow
import com.mytv.core.designsystem.MyTvColors
import com.mytv.core.designsystem.PrimaryActionButton
import com.mytv.core.designsystem.RowLabel
import com.mytv.core.designsystem.SecondaryActionButton
import com.mytv.core.model.MediaItem

/**
 * Home（ui-wireframes-v1.html #home）：
 * 继续观看 → 最近添加 → 分库入口；默认焦点在继续观看第一张。
 * 空态（#empty）：还没有媒体 → 去设置媒体库 / 浏览文件。
 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun HomeScreen(
    continueWatching: List<MediaItem> = emptyList(),
    recentAdded: List<MediaItem> = emptyList(),
    movieCount: Int = 0,
    tvShowCount: Int = 0,
    onMediaClick: (MediaItem) -> Unit = {},
    onOpenMovies: () -> Unit = {},
    onOpenShows: () -> Unit = {},
    onOpenFiles: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
) {
    val isEmpty = continueWatching.isEmpty() && recentAdded.isEmpty()

    if (isEmpty) {
        HomeEmptyState(
            onGoLibrary = onOpenSettings,
            onBrowseFiles = onOpenFiles,
        )
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MyTvColors.Background)
            .padding(horizontal = 28.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        HeaderRow(
            title = "首页",
            trailing = {
                Text("扫描完成", color = MyTvColors.TextMuted, style = MaterialTheme.typography.bodySmall)
            },
        )

        RowLabel("继续观看")
        ContinueWatchingRow(continueWatching, onMediaClick)

        RowLabel("最近添加")
        RecentRow(
            items = recentAdded,
            onMediaClick = onMediaClick,
            requestInitialFocus = continueWatching.isEmpty(),
        )

        RowLabel("分库入口")
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            LibraryPortal("电影库", "$movieCount 部", onOpenMovies, Modifier.weight(1f))
            LibraryPortal("剧集库", "$tvShowCount 部", onOpenShows, Modifier.weight(1f))
        }
    }
}

/** 继续观看：海报 + 底部进度条（40%/70%/20%），默认焦点第一张。 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun ContinueWatchingRow(
    items: List<MediaItem>,
    onMediaClick: (MediaItem) -> Unit,
) {
    val firstFocus = remember { FocusRequester() }
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        contentPadding = PaddingValues(end = 24.dp),
    ) {
        items(items, key = { it.id }) { item ->
            val progress = if (item.durationMs > 0) {
                (item.lastPlayPositionMs.toFloat() / item.durationMs).coerceIn(0f, 1f)
            } else 0f
            Column(
                modifier = Modifier.width(150.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                FocusableCard(
                    onClick = { onMediaClick(item) },
                    modifier = Modifier
                        .size(width = 150.dp, height = 90.dp)
                        .then(if (item == items.first()) Modifier.focusRequester(firstFocus) else Modifier),
                    shape = RoundedCornerShape(6.dp),
                ) {
                    PosterBox(item, Modifier.fillMaxSize())
                    // 进度条：底 #444 + 已播白（对齐 .cw .bar）
                    Box(
                        Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .height(4.dp)
                            .background(Color(0xFF444444)),
                    ) {
                        Box(
                            Modifier
                                .fillMaxWidth(progress)
                                .height(4.dp)
                                .background(Color.White),
                        )
                    }
                }
                Text(
                    text = item.title,
                    color = MyTvColors.TextPrimary,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
    LaunchedEffect(Unit) {
        if (items.isNotEmpty()) {
            withFrameNanos { }
            firstFocus.requestFocus()
        }
    }
}

/** 最近添加：海报 + 标题。 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun RecentRow(
    items: List<MediaItem>,
    onMediaClick: (MediaItem) -> Unit,
    requestInitialFocus: Boolean,
) {
    val firstFocus = remember { FocusRequester() }
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        contentPadding = PaddingValues(end = 24.dp),
    ) {
        items(items.take(8), key = { it.id }) { item ->
            Column(
                modifier = Modifier.width(110.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                FocusableCard(
                    onClick = { onMediaClick(item) },
                    modifier = Modifier
                        .size(width = 110.dp, height = 165.dp)
                        .then(if (item == items.first()) Modifier.focusRequester(firstFocus) else Modifier),
                    shape = RoundedCornerShape(4.dp),
                ) {
                    PosterBox(item, Modifier.fillMaxSize())
                }
                Text(
                    text = item.title,
                    color = MyTvColors.TextPrimary,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
    LaunchedEffect(requestInitialFocus, items.firstOrNull()?.id) {
        if (requestInitialFocus && items.isNotEmpty()) {
            withFrameNanos { }
            firstFocus.requestFocus()
        }
    }
}

/** 分库入口：迷你海报堆（三张叠放 4dp 间距）+ 库名 + 条数 + 查看全部。 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun LibraryPortal(
    title: String,
    count: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    FocusableCard(
        onClick = onClick,
        modifier = modifier.height(150.dp),
        shape = RoundedCornerShape(8.dp),
    ) {
        Box(Modifier.fillMaxSize().background(MyTvColors.Surface, RoundedCornerShape(8.dp))) {
            // 海报堆
            Row(
                Modifier.align(Alignment.CenterStart).padding(start = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                listOf(0, -8, -16).forEach { depth ->
                    Box(
                        Modifier
                            .size(width = 56.dp, height = 84.dp)
                            .offset(x = depth.dp)
                            .background(MyTvColors.Poster, RoundedCornerShape(4.dp))
                            .then(
                                if (depth == 0) Modifier.background(MyTvColors.Poster, RoundedCornerShape(4.dp)) else Modifier,
                            ),
                    )
                }
            }
            Column(
                Modifier.align(Alignment.CenterEnd).padding(end = 28.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(title, color = MyTvColors.TextPrimary, style = MaterialTheme.typography.titleMedium)
                RowLabel(count)
                Text("查看全部 →", color = MyTvColors.Accent, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

/** 海报（Phase 1：Coil 真图 + 回退）。 */
@Composable
private fun PosterBox(item: MediaItem, modifier: Modifier = Modifier) {
    AsyncPoster(
        url = item.posterPath,
        fallbackText = item.title,
        modifier = modifier,
    )
}

/** 空态（线框 #empty）。 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun HomeEmptyState(
    onGoLibrary: () -> Unit,
    onBrowseFiles: () -> Unit,
) {
    val primaryFocus = remember { FocusRequester() }
    Column(
        modifier = Modifier.fillMaxSize().background(MyTvColors.Background),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text("还没有媒体", color = MyTvColors.TextPrimary, style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(10.dp))
        Text(
            "添加 OpenList 服务器并扫描媒体库，或直接浏览网盘文件",
            color = MyTvColors.TextMuted,
            style = MaterialTheme.typography.bodyMedium,
        )
        Spacer(Modifier.height(22.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            PrimaryActionButton(
                text = "去设置媒体库",
                onClick = onGoLibrary,
                modifier = Modifier.focusRequester(primaryFocus),
            )
            SecondaryActionButton("浏览文件", onClick = onBrowseFiles)
        }
    }
    LaunchedEffect(Unit) {
        withFrameNanos { }
        primaryFocus.requestFocus()
    }
}
