@file:OptIn(ExperimentalTvMaterial3Api::class)

package com.mytv.feature.library

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import com.mytv.core.database.AppDatabase
import com.mytv.core.datastore.TmdbConfigStore
import com.mytv.core.designsystem.AsyncPoster
import com.mytv.core.designsystem.Chip
import com.mytv.core.designsystem.FocusableCard
import com.mytv.core.designsystem.FocusableListRow
import com.mytv.core.designsystem.HeaderRow
import com.mytv.core.designsystem.MyTvColors
import com.mytv.core.designsystem.PrimaryActionButton
import com.mytv.core.designsystem.RowLabel
import com.mytv.core.designsystem.SecondaryActionButton
import com.mytv.core.model.MediaItem
import com.mytv.core.model.MediaType
import com.mytv.library.scraper.FilenameParser
import com.mytv.library.scraper.TmdbScraper
import com.mytv.library.scraper.TmdbSearchResult
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** 海报（Phase 1：Coil 真图 + 回退）。 */
@Composable
internal fun PosterPlaceholder(
    title: String,
    posterPath: String = "",
    modifier: Modifier = Modifier,
) {
    AsyncPoster(
        url = posterPath.ifBlank { null },
        fallbackText = title,
        modifier = modifier,
    )
}

/** 电影详情（ui-wireframes-v1.html #detail）：左海报 + 右信息 + 三个操作按钮。
 *  Phase 5：元数据（类型/时长）从 TMDB 详情实时拉取，进度从 lastPlayPositionMs 动态显示。 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun MovieDetailScreen(
    item: MediaItem,
    versions: List<MediaItem> = emptyList(),
    onBack: () -> Unit,
    onPlay: (MediaItem) -> Unit,
    onRematch: () -> Unit,
) {
    val context = LocalContext.current
    val tmdbStore = remember(context) { TmdbConfigStore(context) }
    val tmdbKey = remember(context) { tmdbStore.load().apiKey }
    val scraper = remember(tmdbKey) { TmdbScraper(tmdbKey) }
    var metaLine by remember { mutableStateOf("") }
    val continueFocus = remember { FocusRequester() }

    // 动态元数据：类型 · 时长（TMDB detail 接口）
    LaunchedEffect(item.tmdbId) {
        if (item.tmdbId > 0) {
            val detail = try { scraper.getMovieDetail(item.tmdbId) } catch (_: Exception) { null }
            if (detail != null) {
                val parts = mutableListOf<String>()
                if (detail.genres.isNotEmpty()) parts.add(detail.genres.joinToString(" / "))
                if (detail.runtimeMin > 0) parts.add("${detail.runtimeMin} 分钟")
                metaLine = parts.joinToString(" · ")
            }
        }
    }

    var selectedVersion by remember(item.id, versions) {
        mutableStateOf(versions.firstOrNull { it.id == item.id } ?: item)
    }
    val selectedHasProgress = selectedVersion.lastPlayPositionMs > 0 &&
        (selectedVersion.durationMs <= 0 || selectedVersion.lastPlayPositionMs < selectedVersion.durationMs)
    LaunchedEffect(Unit) { continueFocus.requestFocus() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 28.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        HeaderRow(
            title = "电影详情",
            trailing = { SecondaryActionButton("返回", onClick = onBack) },
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(28.dp),
        ) {
            PosterPlaceholder(
                title = item.title,
                posterPath = item.posterPath,
                modifier = Modifier.size(width = 240.dp, height = 360.dp),
            )

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = "${item.title}${if (item.releaseYear.isNotBlank()) " (${item.releaseYear})" else ""} · ★ ${item.rating}",
                    color = MyTvColors.TextPrimary,
                    style = MaterialTheme.typography.headlineSmall,
                )
                if (metaLine.isNotBlank()) {
                    Text(
                        text = metaLine,
                        color = MyTvColors.TextMuted,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                if (selectedVersion.playPath.isNotBlank()) {
                    Text(
                        text = "文件：${selectedVersion.playPath}",
                        color = MyTvColors.TextMuted,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (versions.size > 1) {
                    Text("版本（${versions.size}）", color = MyTvColors.TextPrimary, style = MaterialTheme.typography.titleMedium)
                    LazyColumn(
                        modifier = Modifier.height(110.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        items(versions, key = { it.id }) { version ->
                            FocusableListRow(
                                onClick = { selectedVersion = version },
                                modifier = if (selectedVersion.id == version.id) {
                                    Modifier.background(MyTvColors.Surface2)
                                } else Modifier,
                            ) {
                                Text(
                                    text = version.playPath.substringAfterLast('/').ifBlank { version.title },
                                    modifier = Modifier.weight(1f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    color = MyTvColors.TextPrimary,
                                )
                                if (version.lastPlayPositionMs > 0) {
                                    Text("已观看", color = MyTvColors.Ok, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }
                }
                Text(
                    text = item.overview.ifBlank { "暂无简介。可在设置中重新匹配 TMDB 元数据。" },
                    color = MyTvColors.TextMuted,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (selectedHasProgress) {
                        PrimaryActionButton(
                            "从 ${formatClock(selectedVersion.lastPlayPositionMs)} 继续",
                            onClick = { onPlay(selectedVersion) },
                            modifier = Modifier.focusRequester(continueFocus),
                        )
                        SecondaryActionButton("▶ 播放", onClick = { onPlay(selectedVersion) })
                    } else {
                        PrimaryActionButton(
                            "▶ 播放",
                            onClick = { onPlay(selectedVersion) },
                            modifier = Modifier.focusRequester(continueFocus),
                        )
                    }
                    SecondaryActionButton("重新匹配 TMDB", onClick = onRematch)
                }
            }
        }
    }
}

/** 剧集详情（ui-wireframes-v1.html #show）：详情区 + 季 chips + 集列表；焦点在下一集未看完。
 *  Phase 5：集列表接 Room 真实 EPISODE 数据，元数据动态，季 chips 由数据派生。 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun ShowDetailScreen(
    item: MediaItem,
    episodes: List<MediaItem> = emptyList(),
    onBack: () -> Unit,
    onPlay: () -> Unit,
    onPlayEpisode: (MediaItem) -> Unit = { onPlay() },
    onRematch: () -> Unit,
) {
    val context = LocalContext.current
    val tmdbStore = remember(context) { TmdbConfigStore(context) }
    val tmdbKey = remember(context) { tmdbStore.load().apiKey }
    val scraper = remember(tmdbKey) { TmdbScraper(tmdbKey) }
    var metaLine by remember { mutableStateOf("") }
    var selectedSeason by remember { mutableStateOf(0) }
    // 选中的分集（点击底部卡片后在当前页展示该集信息，不跳转）
    var selectedEpisode by remember { mutableStateOf<MediaItem?>(null) }
    var episodeOverview by remember { mutableStateOf<String?>(null) }
    val detailFocus = remember { FocusRequester() }
    val episodeFocus = remember { FocusRequester() }

    // 选中分集后拉取分集简介（TMDB episode API），拉不到时兑底用剧的简介
    LaunchedEffect(selectedEpisode?.id) {
        val ep = selectedEpisode
        episodeOverview = null
        if (ep != null && tmdbKey.isNotBlank() && ep.tmdbId > 0 && ep.seasonNumber > 0 && ep.episodeNumber > 0) {
            episodeOverview = try {
                scraper.getEpisodeDetails(ep.tmdbId, ep.seasonNumber, ep.episodeNumber)
                    ?.overview?.takeIf { it.isNotBlank() }
            } catch (_: Exception) {
                null
            }
        }
    }

    // 动态元数据：类型 · 集数 · 单集时长
    LaunchedEffect(item.tmdbId, episodes.size) {
        if (item.tmdbId > 0) {
            val detail = try { scraper.getTvShowDetail(item.tmdbId) } catch (_: Exception) { null }
            if (detail != null) {
                val parts = mutableListOf<String>()
                if (detail.genres.isNotEmpty()) parts.add(detail.genres.joinToString(" / "))
                if (episodes.isNotEmpty()) parts.add("${episodes.size} 集")
                if (detail.runtimeMin > 0) parts.add("${detail.runtimeMin} 分钟/集")
                metaLine = parts.joinToString(" · ")
            }
        } else if (episodes.isNotEmpty()) {
            metaLine = "${episodes.size} 集"
        }
    }

    val seasons = remember(episodes) { episodes.map { it.seasonNumber }.distinct().sorted() }
    val currentSeason = if (selectedSeason in seasons) selectedSeason else (seasons.firstOrNull() ?: 1)
    val seasonEpisodes = remember(episodes, currentSeason) { episodes.filter { it.seasonNumber == currentSeason } }
    // 当前播放集：有播放进度且未看完的集（取进度最高的），否则第一集
    val currentIndex = remember(seasonEpisodes) {
        seasonEpisodes
            .mapIndexed { i, e -> i to e }
            .filter { (_, e) -> e.lastPlayPositionMs > 0 && (e.durationMs <= 0 || e.lastPlayPositionMs < e.durationMs * 0.95) }
            .maxByOrNull { (_, e) -> e.lastPlayPositionMs }
            ?.first ?: 0
    }
    val episodeListState = rememberLazyListState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 28.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        HeaderRow(
            title = "剧集详情",
            trailing = { SecondaryActionButton("返回", onClick = onBack) },
        )

        // 详情区
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            PosterPlaceholder(
                title = item.title,
                posterPath = item.posterPath,
                modifier = Modifier.size(width = 160.dp, height = 240.dp),
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "${item.title}${if (item.releaseYear.isNotBlank()) " (${item.releaseYear})" else ""} · ★ ${item.rating}",
                    color = MyTvColors.TextPrimary,
                    style = MaterialTheme.typography.headlineSmall,
                )
                if (metaLine.isNotBlank()) {
                    Text(
                        text = metaLine,
                        color = MyTvColors.TextMuted,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                if ((selectedEpisode?.playPath ?: item.playPath).isNotBlank()) {
                    Text(
                        text = "文件：${selectedEpisode?.playPath ?: item.playPath}",
                        color = MyTvColors.TextMuted,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (selectedEpisode != null) {
                    // 选中分集：显示分集剧情介绍
                    Text("分集剧情", color = MyTvColors.TextPrimary, style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = episodeOverview ?: item.overview.ifBlank { "暂无简介。" },
                        color = MyTvColors.TextMuted,
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis,
                    )
                } else {
                    Text(
                        text = item.overview.ifBlank { "暂无简介。" },
                        color = MyTvColors.TextMuted,
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    val hasProgress = item.lastPlayPositionMs > 0
                    val continueLabel = if (hasProgress) {
                        "▶ 继续 S%02dE%02d".format(item.seasonNumber, item.episodeNumber)
                    } else {
                        "▶ 播放 S%02dE%02d".format(item.seasonNumber, item.episodeNumber)
                    }
                    val playTarget = selectedEpisode
                    PrimaryActionButton(
                        text = when {
                            playTarget != null && playTarget.seasonNumber > 0 ->
                                "▶ 播放 S%02dE%02d".format(playTarget.seasonNumber, playTarget.episodeNumber)
                            playTarget != null -> "▶ 播放"
                            item.seasonNumber > 0 -> continueLabel
                            else -> "▶ 播放"
                        },
                        onClick = { if (playTarget != null) onPlayEpisode(playTarget) else onPlay() },
                        modifier = Modifier.focusRequester(detailFocus),
                    )
                    SecondaryActionButton("重新匹配 TMDB", onClick = onRematch)
                }
            }
        }

        if (seasonEpisodes.isEmpty()) {
            RowLabel("该剧暂无分集数据，请先在设置中扫描媒体库。")
        } else {
            // 季 chips（由数据派生）
            RowLabel("选择季度")
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                seasons.forEach { season ->
                    Chip(
                        text = "第 $season 季",
                        selected = season == currentSeason,
                        onClick = { selectedSeason = season },
                    )
                }
            }

            // 集列表（横向卡片，自动定位当前播放集）
            RowLabel(
                if (currentIndex in seasonEpisodes.indices && seasonEpisodes[currentIndex].episodeNumber > 0) {
                    "分集 · 正在播放 E%02d".format(seasonEpisodes[currentIndex].episodeNumber)
                } else "分集",
            )
            LazyRow(
                state = episodeListState,
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(seasonEpisodes, key = { it.id }) { episode ->
                    val index = seasonEpisodes.indexOf(episode)
                    val progress = if (episode.durationMs > 0) {
                        (episode.lastPlayPositionMs.toFloat() / episode.durationMs).coerceIn(0f, 1f)
                    } else 0f
                    EpisodeCard(
                        episode = episode,
                        progress = progress,
                        isCurrent = index == currentIndex,
                        isSelected = selectedEpisode?.id == episode.id,
                        episodeFocus = episodeFocus,
                        onClick = { selectedEpisode = episode },
                    )
                }
            }
        }
        LaunchedEffect(currentSeason, seasonEpisodes.size) {
            if (seasonEpisodes.isNotEmpty()) {
                episodeListState.scrollToItem(currentIndex.coerceIn(0, seasonEpisodes.lastIndex))
                episodeFocus.requestFocus()
            } else {
                detailFocus.requestFocus()
            }
        }
    }
}

/** 分集横向卡片：集号 + 剧名 + 进度条 + 观看状态；当前播放集高亮并承载自动定位焦点。 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun EpisodeCard(
    episode: MediaItem,
    progress: Float,
    isCurrent: Boolean,
    isSelected: Boolean,
    episodeFocus: FocusRequester,
    onClick: () -> Unit,
) {
    FocusableCard(
        onClick = onClick,
        modifier = Modifier
            .width(240.dp)
            .height(110.dp)
            .then(if (isCurrent) Modifier.focusRequester(episodeFocus) else Modifier)
            .then(
                if (isSelected) Modifier.border(2.dp, MyTvColors.Accent, RoundedCornerShape(8.dp))
                else Modifier,
            ),
    ) {
        Row(
            modifier = Modifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // 剧集海报缩略图（该剧 TMDB 海报，各集一致）
            AsyncPoster(
                url = episode.posterPath.ifBlank { null },
                fallbackText = episode.title,
                modifier = Modifier.size(width = 64.dp, height = 110.dp),
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "E%02d".format(episode.episodeNumber),
                        color = MyTvColors.Accent,
                        style = MaterialTheme.typography.labelLarge,
                    )
                    if (isCurrent) {
                        Text(
                            text = "播放中",
                            color = MyTvColors.Accent,
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
                }
                Text(
                    text = episode.title,
                    color = MyTvColors.TextPrimary,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .background(MyTvColors.Surface2),
                    ) {
                        if (progress > 0f) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(progress)
                                    .height(4.dp)
                                    .background(MyTvColors.Accent),
                            )
                        }
                    }
                    Text(
                        text = when {
                            episode.lastPlayPositionMs <= 0 -> "未看"
                            progress >= 0.95f -> "已看完"
                            else -> "${(progress * 100).toInt()}%"
                        },
                        color = when {
                            progress >= 0.95f -> MyTvColors.Ok
                            else -> MyTvColors.TextMuted
                        },
                        style = MaterialTheme.typography.labelSmall,
                    )
                }
            }
        }
    }
}

/** 手动匹配（ui-wireframes-v1.html #match，全屏）：类型 chips + 关键字 + 结果列表 + 绑定。
 *  Phase 4：接真实 TmdbScraper.searchMovie / searchTvShow + Room 绑定。 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun TmdbMatchScreen(
    fileName: String,
    mediaId: String? = null,
    onBack: () -> Unit,
    onBound: () -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val tmdbStore = remember(context) { TmdbConfigStore(context) }
    val tmdbConfig = remember(context) { tmdbStore.load() }
    val scraper = remember(tmdbConfig.apiKey) { TmdbScraper(tmdbConfig.apiKey) }
    val dao = remember(context) { AppDatabase.getInstance(context).mediaDao() }

    val parsed = remember(fileName) { FilenameParser.parse(fileName) }
    var keyword by remember(fileName) { mutableStateOf(if (parsed.cleanTitle.isNotBlank()) parsed.cleanTitle else fileName.substringBeforeLast(".").replace(".", " ").replace("_", " ").trim()) }
    var isTvShow by remember(fileName) { mutableStateOf(parsed.isTvShow) }
    var results by remember { mutableStateOf<List<TmdbSearchResult>>(emptyList()) }
    var isSearching by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf<TmdbSearchResult?>(null) }
    var bound by remember { mutableStateOf(false) }
    // 上次绑定的结果标识（重新选择其他结果时恢复可再次绑定）
    var boundResultKey by remember { mutableStateOf<String?>(null) }
    var syncResult by remember { mutableStateOf<String?>(null) }
    // 同目录级联匹配进度（找到几个文件 / 正在处理第几个）
    var cascadeProgress by remember { mutableStateOf<CascadeProgress?>(null) }
    val keywordFocus = remember { FocusRequester() }
    val searchFocus = remember { FocusRequester() }
    val bindFocus = remember { FocusRequester() }

    suspend fun doSearch() {
        if (keyword.isBlank() || tmdbConfig.apiKey.isBlank()) return
        isSearching = true
        try {
            results = if (isTvShow) scraper.searchTvShow(keyword) else scraper.searchMovie(keyword)
        } catch (e: Exception) {
            results = emptyList()
        }
        isSearching = false
    }

    // 首次自动搜索
    LaunchedEffect(Unit) {
        // 初始焦点放“搜索”按钮：避免 TV 遥控器被输入框拦截，D-pad 走不出搜索框
        try { searchFocus.requestFocus() } catch (_: Exception) {}
        doSearch()
    }

    // 选中结果后：焦点自动跳到绑定按钮（按钮固定在底部，不随结果列表滚动）
    // 选中结果后：焦点自动跳到绑定按钮（按钮固定在底部，不随结果列表滚动）；
    // 若换成其他结果，恢复可再次绑定（已完成信息保留，直到重新绑定）
    LaunchedEffect(selected) {
        if (selected != null) {
            try { bindFocus.requestFocus() } catch (_: Exception) {}
            val key = "${selected!!.tmdbId}:${selected!!.title}"
            if (key != boundResultKey) bound = false
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MyTvColors.Background)
            .padding(horizontal = 28.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        HeaderRow(
            title = "手动匹配 TMDB",
            trailing = { SecondaryActionButton("返回", onClick = onBack) },
        )
        Text("原文件：$fileName", color = MyTvColors.TextMuted, style = MaterialTheme.typography.bodySmall)

        if (tmdbConfig.apiKey.isBlank()) {
            Text("⚠️ 未配置 TMDB API Key，请在设置 -> TMDB 中填写。", color = MyTvColors.Danger)
        }

        // 类型 chips
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Chip(text = "电影", selected = !isTvShow, onClick = {
                isTvShow = false
                scope.launch { doSearch() }
            })
            Chip(text = "剧集", selected = isTvShow, onClick = {
                isTvShow = true
                scope.launch { doSearch() }
            })
        }

        // 搜索栏
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            BasicTextField(
                value = keyword,
                onValueChange = { keyword = it },
                singleLine = true,
                textStyle = TextStyle(color = Color.White),
                cursorBrush = SolidColor(Color.White),
                modifier = Modifier
                    .width(360.dp)
                    .background(MyTvColors.Surface2, RoundedCornerShape(6.dp))
                    .focusRequester(keywordFocus)
                    // TV 遥控器：方向键不消费，交给焦点系统（否则 D-pad 走不出输入框）
                    .onPreviewKeyEvent { ev ->
                        if (ev.type == KeyEventType.KeyDown && ev.key in listOf(
                                Key.DirectionUp,
                                Key.DirectionDown,
                                Key.DirectionLeft,
                                Key.DirectionRight,
                                Key.DirectionCenter,
                            )
                        ) {
                            false
                        } else false
                    }
                    .padding(horizontal = 12.dp, vertical = 10.dp),
            )
            PrimaryActionButton(
                "搜索",
                onClick = { scope.launch { doSearch() } },
                modifier = Modifier.focusRequester(searchFocus),
            )
        }

        RowLabel(if (isSearching) "搜索中…" else "搜索结果 (${results.size})")

        // 结果列表
        if (!isSearching && results.isEmpty() && keyword.isNotBlank()) {
            Text("未找到匹配结果，请尝试修改关键词。", color = MyTvColors.TextMuted, style = MaterialTheme.typography.bodyMedium)
        } else if (isSearching) {
            Text("正在连接 TMDB…", color = MyTvColors.TextMuted, style = MaterialTheme.typography.bodyMedium)
        }

        // 绑定区（LazyColumn footer）：D-pad 从结果列表 DOWN 可连续聚焦到绑定按钮
        @Composable
        fun bindFooter() {
            if (selected != null && mediaId != null) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    PrimaryActionButton(
                        text = when {
                            bound -> "已绑定 ✓"
                            selected!!.isTvShow -> "绑定并匹配同目录剧集"
                            else -> "绑定并更新元数据"
                        },
                        modifier = Modifier.focusRequester(bindFocus),
                        onClick = {
                            scope.launch {
                                cascadeProgress = CascadeProgress(phase = "正在绑定当前文件…")
                                val entity = dao.getById(mediaId) ?: return@launch
                                val chosen = selected!!
                                // 1) 当前文件：以 TMDB 识别结果（剧集/电影）为准更新类型，决定归入剧集库或电影库
                                val updated = entity.withTmdbBinding(chosen, parsed)
                                dao.upsert(updated)
                                bound = true
                                boundResultKey = "${chosen.tmdbId}:${chosen.title}"

                                // 2) 剧集结果：同目录级联匹配（同一部剧的未识别集 + 已绑错的改绑）
                                val parentDir = entity.playPath.substringBeforeLast('/')
                                val allSiblings = dao.getByPlayPathPrefix("$parentDir/%")
                                val (cascadeUpdates, stats) = MediaCascadeMatcher.buildUpdatesWithReassign(
                                    chosen = chosen,
                                    current = entity,
                                    parsed = parsed,
                                    allSiblings = allSiblings,
                                )
                                if (cascadeUpdates.isNotEmpty()) {
                                    cascadeProgress = CascadeProgress(
                                        phase = "已找到 ${stats.total} 个同目录文件" +
                                            if (stats.reassigned > 0) "（含 ${stats.reassigned} 个将改绑）" else "，正在逐个匹配…",
                                        total = stats.total,
                                    )
                                    cascadeUpdates.forEachIndexed { i, item ->
                                        cascadeProgress = CascadeProgress(
                                            phase = "正在处理第 ${i + 1}/${stats.total} 个文件",
                                            done = i + 1,
                                            total = stats.total,
                                        )
                                        dao.upsert(item)
                                        delay(80) // 留出一帧让进度可见
                                    }
                                }
                                cascadeProgress = CascadeProgress(
                                    phase = "完成：匹配 ${stats.matched} 个" +
                                        if (stats.reassigned > 0) "，改绑 ${stats.reassigned} 个" else "" +
                                        if (stats.corrected > 0) "，修正集序 ${stats.corrected} 个" else "" +
                                        if (stats.skipped > 0) "，跳过 ${stats.skipped} 个无法识别集序的文件" else "",
                                    total = stats.total,
                                    done = stats.total,
                                )
                                syncResult = buildString {
                                    append(if (chosen.isTvShow) "已绑定本集 ✓ 已归入剧集库" else "已绑定 ✓ 已归入电影库")
                                    if (stats.matched > 0) append("，并同步同目录 ${stats.matched} 个未识别集")
                                    if (stats.reassigned > 0) append("，改绑 ${stats.reassigned} 个错绑条目")
                                    if (stats.corrected > 0) append("，修正 ${stats.corrected} 个集序")
                                    if (stats.skipped > 0) append("，跳过 ${stats.skipped} 个无法识别集序的文件")
                                }
                                // 不再自动返回：完成信息保持显示，直到用户再次绑定其他结果或手动返回
                            }
                        },
                        enabled = !bound,
                    )
                    cascadeProgress?.let { p ->
                        Text(
                            text = p.phase,
                            color = MyTvColors.Accent,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        if (p.total > 0 && p.done < p.total) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(4.dp)
                                    .background(MyTvColors.Surface2),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(if (p.total > 0) p.done.toFloat() / p.total else 0f)
                                        .height(4.dp)
                                        .background(MyTvColors.Accent),
                                )
                            }
                        }
                    }
                    syncResult?.let {
                        Text(it, color = MyTvColors.Ok, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            items(results) { result ->
                FocusableListRow(
                    onClick = { selected = result },
                    modifier = if (selected?.tmdbId == result.tmdbId) {
                        Modifier.background(MyTvColors.Surface2)
                    } else Modifier,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        AsyncPoster(
                            url = result.posterPath.ifBlank { null },
                            fallbackText = result.title,
                            modifier = Modifier.size(width = 40.dp, height = 60.dp),
                        )
                        Column {
                            Text(
                                "${result.title}${if (result.releaseYear.isNotBlank()) " (${result.releaseYear})" else ""}",
                                color = MyTvColors.TextPrimary,
                                maxLines = 1,
                            )
                            Text(
                                "评分 ${result.rating} · ${if (result.isTvShow) "剧集" else "电影"}",
                                color = MyTvColors.TextMuted,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }
            }
        }

        // 绑定区固定在底部（不随结果滚动）；选中结果后焦点已自动跳到绑定按钮
        bindFooter()
    }
}

private fun formatClock(positionMs: Long): String {
    val totalSeconds = (positionMs.coerceAtLeast(0L) / 1000L)
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) {
        "%d:%02d:%02d".format(hours, minutes, seconds)
    } else {
        "%02d:%02d".format(minutes, seconds)
    }
}

/** 同目录级联匹配的进度状态（TmdbMatchScreen 绑定按钮触发后展示）。 */
private data class CascadeProgress(
    val phase: String,
    val done: Int = 0,
    val total: Int = 0,
)
