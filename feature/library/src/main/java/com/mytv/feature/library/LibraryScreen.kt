@file:OptIn(ExperimentalTvMaterial3Api::class)

package com.mytv.feature.library

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.tv.foundation.lazy.grid.TvGridCells
import androidx.tv.foundation.lazy.grid.TvLazyVerticalGrid
import androidx.tv.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.mytv.core.datastore.ServerConfigStore
import com.mytv.core.designsystem.AppIcons
import com.mytv.core.designsystem.AsyncPoster
import com.mytv.core.designsystem.FocusableCard
import com.mytv.core.designsystem.FocusableListRow
import com.mytv.core.designsystem.HeaderRow
import com.mytv.core.designsystem.MyTvColors
import com.mytv.core.designsystem.PrimaryActionButton
import com.mytv.core.designsystem.SecondaryActionButton
import com.mytv.core.model.FileNode
import com.mytv.core.model.FileType
import com.mytv.core.model.MediaItem
import com.mytv.core.model.MediaType
import com.mytv.core.model.StorageConfig
import kotlinx.coroutines.launch

/**
 * 电影库 / 剧集库（ui-wireframes-v1.html #movies）：2:3 海报网格 5 列，
 * 标题 + 「排序：最近添加」，默认焦点第一张海报。
 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun MediaLibraryScreen(
    title: String,
    mediaType: MediaType,
    items: List<MediaItem> = emptyList(),
    onMediaClick: (MediaItem) -> Unit = {},
) {
    if (items.isEmpty()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 28.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            HeaderRow(title = title)
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text("媒体库为空", color = MyTvColors.TextPrimary, style = MaterialTheme.typography.titleLarge)
                    Text("请到 设置 → 媒体库 → 扫描媒体库", color = MyTvColors.TextMuted)
                }
            }
        }
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 28.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        HeaderRow(
            title = title,
            trailing = {
                Text("排序：最近添加", color = MyTvColors.TextMuted, style = MaterialTheme.typography.bodySmall)
            },
        )

        TvLazyVerticalGrid(
            columns = TvGridCells.Fixed(5),
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            contentPadding = PaddingValues(bottom = 16.dp),
        ) {
            itemsIndexed(items, key = { _, item -> item.id + title }) { index, item ->
                LibraryPosterCard(item, isFirst = index == 0, onClick = { onMediaClick(item) })
            }
        }
    }
}

/** 2:3 海报卡（线框 .grid .card）：海报占位 + 年份 + 评分；默认焦点第一张。 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun LibraryPosterCard(
    item: MediaItem,
    isFirst: Boolean = false,
    onClick: () -> Unit,
) {
    val firstFocus = remember { FocusRequester() }
    FocusableCard(
        onClick = onClick,
        modifier = Modifier
            .aspectRatio(2f / 3f)
            .then(if (isFirst) Modifier.focusRequester(firstFocus) else Modifier),
        shape = RoundedCornerShape(4.dp),
    ) {
        AsyncPoster(
            url = item.posterPath,
            fallbackText = item.title,
            modifier = Modifier.fillMaxSize(),
        )
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(MyTvColors.Surface.copy(alpha = 0.92f))
                .padding(horizontal = 6.dp, vertical = 4.dp),
        ) {
            Text(
                text = item.title,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = MyTvColors.TextPrimary,
                style = MaterialTheme.typography.labelLarge,
            )
            Text(
                text = cardMetaLine(item),
                maxLines = 1,
                color = MyTvColors.TextMuted,
                style = MaterialTheme.typography.labelSmall,
            )
        }
        LaunchedEffect(isFirst) { if (isFirst) firstFocus.requestFocus() }
    }
}

/** 文件浏览器（ui-wireframes-v1.html #files）：描边图标 + 路径 + 文件列表。 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun FileBrowserScreen(
    onPlayFile: (name: String, path: String) -> Unit = { _, _ -> },
    onOpenSettings: () -> Unit = {},
) {
    val context = LocalContext.current
    val configStore = remember(context) { ServerConfigStore(context) }
    val savedConfig = remember(context) { configStore.load() }
    val viewModel = remember { FileBrowserViewModel() }
    val uiState by viewModel.uiState.collectAsState()
    val scope = rememberCoroutineScope()

    LaunchedEffect(savedConfig) {
        if (savedConfig == null) return@LaunchedEffect
        viewModel.open(
            config = StorageConfig(
                baseUrl = savedConfig.baseUrl,
                username = savedConfig.username,
                password = savedConfig.password,
            ),
            rootPath = savedConfig.rootPath,
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 28.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        when (val state = uiState) {
            FileBrowserUiState.Idle -> EmptyBrowserState(
                title = "没有已保存的服务器",
                message = "请先到设置中保存并测试 OpenList 配置。",
                actionLabel = "去设置",
                onAction = onOpenSettings,
            )
            FileBrowserUiState.Loading -> LoadingBrowserState()
            is FileBrowserUiState.Error -> ErrorBrowserState(
                path = state.path,
                message = state.message,
                onRetry = { scope.launch { viewModel.load(state.path) } },
            )
            is FileBrowserUiState.Content -> {
                BrowserContent(
                    path = state.path,
                    entries = state.entries,
                    canGoUp = viewModel.canGoUp(),
                    onGoUp = { scope.launch { viewModel.goUp() } },
                    onEntryClick = { entry ->
                        if (entry.isDirectory) {
                            scope.launch { viewModel.enterDirectory(entry.path) }
                        } else if (entry.type == FileType.VIDEO) {
                            onPlayFile(entry.name, entry.path)
                        }
                    },
                    onRefresh = { scope.launch { viewModel.load(state.path) } },
                )
            }
        }
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun ColumnScope.BrowserContent(
    path: String,
    entries: List<FileNode>,
    canGoUp: Boolean,
    onGoUp: () -> Unit,
    onEntryClick: (FileNode) -> Unit,
    onRefresh: () -> Unit,
) {
    HeaderRow(
        title = "文件",
        trailing = {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SecondaryActionButton("上级", onClick = onGoUp, enabled = canGoUp)
                SecondaryActionButton("刷新", onClick = onRefresh)
            }
        },
    )
    Text(
        text = path,
        color = MyTvColors.TextMuted,
        style = MaterialTheme.typography.bodyMedium,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )

    if (entries.isEmpty()) {
        EmptyBrowserState("目录为空", "当前目录没有可显示的文件。")
        return
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxWidth()
            .weight(1f),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        items(entries, key = { it.path }) { entry ->
            FocusableListRow(
                onClick = { onEntryClick(entry) },
            ) {
                val icon = if (entry.isDirectory) AppIcons.Folder else AppIcons.Video
                Image(
                    imageVector = icon,
                    contentDescription = null,
                    colorFilter = ColorFilter.tint(
                        if (entry.isDirectory) MyTvColors.Accent else MyTvColors.TextMuted,
                    ),
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    text = entry.name,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = MyTvColors.TextPrimary,
                )
                Text(
                    text = if (entry.isDirectory) "文件夹" else formatSize(entry.size),
                    color = MyTvColors.TextMuted,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun LoadingBrowserState() {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        Text("正在读取 OpenList 目录…", color = MyTvColors.TextMuted)
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun ErrorBrowserState(
    path: String,
    message: String,
    onRetry: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("读取失败：$path", color = MyTvColors.TextPrimary)
        Text(message, color = MyTvColors.Danger)
        SecondaryActionButton("重试", onClick = onRetry)
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun EmptyBrowserState(
    title: String,
    message: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(title, color = MyTvColors.TextPrimary)
            Text(message, color = MyTvColors.TextMuted)
            if (actionLabel != null && onAction != null) {
                Spacer(Modifier.height(8.dp))
                PrimaryActionButton(actionLabel, onClick = onAction)
            }
        }
    }
}

/** 卡片副标题：剧集显示集数，电影显示年份+评分；未匹配条目不显示 ★ 0.0。 */
private fun cardMetaLine(item: MediaItem): String = buildList {
    if (item.episodeCount > 0) add("${item.episodeCount} 集")
    if (item.releaseYear.isNotBlank()) add(item.releaseYear)
    if (item.rating > 0.0) add("★ ${item.rating}")
}.joinToString(" · ")

private fun formatSize(size: Long): String {
    if (size <= 0L) return "-"
    val units = listOf("B", "KB", "MB", "GB", "TB")
    var value = size.toDouble()
    var index = 0
    while (value >= 1024 && index < units.lastIndex) {
        value /= 1024
        index++
    }
    return if (index == 0) "${size} B" else "%.1f %s".format(value, units[index])
}
