@file:OptIn(ExperimentalTvMaterial3Api::class)

package com.mytv.feature.player

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.ui.PlayerView
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.mytv.core.datastore.DanmakuSettings
import com.mytv.core.datastore.DanmakuSettingsStore
import com.mytv.core.datastore.PlaybackSettingsStore
import com.mytv.core.datastore.ServerConfigStore
import com.mytv.core.designsystem.Chip
import com.mytv.core.designsystem.MyTvColors
import com.mytv.core.designsystem.PrimaryActionButton
import com.mytv.core.designsystem.RowLabel
import com.mytv.core.designsystem.SecondaryActionButton
import com.mytv.core.model.DanmakuLoadState
import com.mytv.core.model.MediaItem
import com.mytv.core.model.StorageConfig
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val CONTROLS_AUTO_HIDE_MS = 4_000L

/**
 * 播放器（ui-wireframes-v1.html #player + #danmu）：
 * 全屏渐变底 + 网络弹幕层 + 底部控制条 + 右侧弹幕设置抽屉。
 *
 * Phase 0：filePath 非空时走 OpenList getPlayUrl 解析真实地址。
 * Phase 2：弹幕自动匹配 / 渲染 / 设置持久化 / 手动搜索。
 */
@Composable
fun PlayerScreen(
    item: MediaItem,
    fileName: String? = null,
    filePath: String? = null,
    onBack: () -> Unit,
    @Suppress("UNUSED_PARAMETER")
    onOpenDanmakuSearch: () -> Unit,
    hasNextEpisode: Boolean = false,
    onNext: () -> Unit = {},
    onSavePosition: (positionMs: Long, durationMs: Long) -> Unit = { _, _ -> },
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val scope = rememberCoroutineScope()
    val playerHolder = remember(item.id) { TvVideoPlayer(context) }
    val exoPlayer = remember(item.id) { playerHolder.initializePlayer() }
    val viewModel = remember(item.id) { PlayerViewModel() }
    val uiState by viewModel.uiState.collectAsState()
    val playbackSettings = remember(item.id) { PlaybackSettingsStore(context).load() }
    val currentOnNext by rememberUpdatedState(onNext)
    val currentOnSavePosition by rememberUpdatedState(onSavePosition)
    val canAutoPlayNext by rememberUpdatedState(playbackSettings.autoNext && hasNextEpisode)

    // ---- 弹幕 ----
    val danmakuController = remember(item.id) { DanmakuController() }
    val danmakuSettingsStore = remember(context) { DanmakuSettingsStore(context) }
    var danmakuSettings by remember(item.id) { mutableStateOf(danmakuSettingsStore.load()) }
    val danmakuItems by danmakuController.items.collectAsState()
    val danmakuLoadState by danmakuController.loadState.collectAsState()
    var showDanmakuSearch by remember(item.id) { mutableStateOf(false) }

    val title = fileName ?: item.title
    val subtitle = if (item.mediaType == com.mytv.core.model.MediaType.EPISODE) {
        "S%02dE%02d".format(item.seasonNumber, item.episodeNumber)
    } else {
        ""
    }

    var showDrawer by remember(item.id) { mutableStateOf(false) }
    var isPlaying by remember(item.id) { mutableStateOf(false) }
    var isBuffering by remember(item.id) { mutableStateOf(false) }
    var playbackError by remember(item.id) { mutableStateOf<String?>(null) }
    var positionMs by remember(item.id) { mutableFloatStateOf(0f) }
    var durationMs by remember(item.id) { mutableFloatStateOf(0f) }
    var showControls by remember(item.id) { mutableStateOf(true) }
    var controlsActivity by remember(item.id) { mutableIntStateOf(0) }
    var nextTriggered by remember(item.id) { mutableStateOf(false) }
    val playerFocus = remember(item.id) { FocusRequester() }

    // 播放进度回写引用（onDispose 时读取最新值）
    val saveRef = remember(item.id) { PlayerSaveRef() }

    // ---- Phase 0: 解析真实播放地址 ----
    val configStore = remember(context) { ServerConfigStore(context) }
    val savedConfig = remember(context) { configStore.load() }

    val directPlayUrl = item.playPath.takeIf {
        it.startsWith("http://", ignoreCase = true) || it.startsWith("https://", ignoreCase = true)
    }
    val cloudFilePath = filePath ?: item.playPath.takeIf { it.isNotBlank() && directPlayUrl == null }

    LaunchedEffect(item.id, danmakuSettings.baseUrl) {
        danmakuController.configure(danmakuSettings.baseUrl.trimEnd('/'))
    }

    LaunchedEffect(cloudFilePath, item.id) {
        if (cloudFilePath != null && savedConfig != null) {
            viewModel.resolvePlayUrl(
                StorageConfig(
                    baseUrl = savedConfig.baseUrl,
                    username = savedConfig.username,
                    password = savedConfig.password,
                ),
                cloudFilePath,
            )
        } else if (directPlayUrl != null) {
            viewModel.reset()
        }
    }

    // URL 就绪后开始播放 + 自动匹配弹幕
    LaunchedEffect(uiState) {
        when (val state = uiState) {
            is PlayerUiState.Ready -> {
                playbackError = null
                playerHolder.playUrl(state.url)
                if (playbackSettings.rememberPosition && item.lastPlayPositionMs > 0L) {
                    playerHolder.seekTo(item.lastPlayPositionMs)
                }
                // Phase 2: 自动匹配弹幕
                if (danmakuSettings.enabled && danmakuSettings.autoMatch && fileName != null) {
                    danmakuController.autoMatch(fileName)
                }
            }
            else -> Unit
        }
    }

    // mock 直链回退
    LaunchedEffect(directPlayUrl, uiState, item.id) {
        if (directPlayUrl != null && uiState is PlayerUiState.Idle) {
            playbackError = null
            playerHolder.playUrl(directPlayUrl)
            if (playbackSettings.rememberPosition && item.lastPlayPositionMs > 0L) {
                playerHolder.seekTo(item.lastPlayPositionMs)
            }
        }
    }

    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_ENDED && canAutoPlayNext && !nextTriggered) {
                    nextTriggered = true
                    if (playbackSettings.rememberPosition && saveRef.dur > 0L) {
                        currentOnSavePosition(saveRef.dur, saveRef.dur)
                    }
                    currentOnNext()
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                isPlaying = false
                isBuffering = false
                playbackError = playbackErrorMessage(error)
            }
        }
        exoPlayer.addListener(listener)
        onDispose { exoPlayer.removeListener(listener) }
    }

    // ---- 轮询 ExoPlayer 状态 ----
    LaunchedEffect(exoPlayer) {
        while (true) {
            isBuffering = playerHolder.isBuffering()
            positionMs = playerHolder.currentPositionMs().toFloat().coerceAtLeast(0f)
            durationMs = playerHolder.durationMs().toFloat().coerceAtLeast(0f)
            saveRef.pos = positionMs.toLong()
            saveRef.dur = durationMs.toLong()
            // 每 10 秒回写一次进度
            if (playbackSettings.rememberPosition && saveRef.tick() && saveRef.dur > 0) {
                currentOnSavePosition(saveRef.pos, saveRef.dur)
            }
            delay(500)
        }
    }

    DisposableEffect(item.id) {
        onDispose {
            if (playbackSettings.rememberPosition && saveRef.dur > 0) {
                currentOnSavePosition(saveRef.pos, saveRef.dur)
            }
            playerHolder.release()
        }
    }

    fun revealControls() {
        showControls = true
        controlsActivity++
    }

    fun seekBy(deltaMs: Long) {
        val maxPosition = if (durationMs > 0f) durationMs else Float.MAX_VALUE
        val target = (positionMs + deltaMs).coerceIn(0f, maxPosition)
        playerHolder.seekTo(target.toLong())
        positionMs = target
        revealControls()
    }

    fun playNextEpisode() {
        if (!hasNextEpisode || nextTriggered) return
        nextTriggered = true
        if (playbackSettings.rememberPosition && saveRef.dur > 0L) {
            currentOnSavePosition(saveRef.pos, saveRef.dur)
        }
        currentOnNext()
    }

    fun openDanmakuSearch() {
        focusManager.clearFocus(force = true)
        showDanmakuSearch = true
        controlsActivity++
    }

    LaunchedEffect(showControls, isPlaying, showDrawer, showDanmakuSearch, controlsActivity) {
        if (showControls && isPlaying && !showDrawer && !showDanmakuSearch) {
            delay(CONTROLS_AUTO_HIDE_MS)
            showControls = false
        }
    }

    LaunchedEffect(showControls, showDrawer, showDanmakuSearch) {
        if (!showControls && !showDrawer && !showDanmakuSearch) {
            playerFocus.requestFocus()
        }
    }

    BackHandler {
        when {
            showDanmakuSearch -> showDanmakuSearch = false
            showDrawer -> showDrawer = false
            showControls -> showControls = false
            else -> onBack()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .focusRequester(playerFocus)
            .focusable()
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyUp || showDrawer || showDanmakuSearch) {
                    false
                } else if (showControls) {
                    controlsActivity++
                    false
                } else {
                    when (event.key) {
                        Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> {
                            revealControls()
                            true
                        }
                        Key.DirectionLeft -> {
                            seekBy(-30_000L)
                            true
                        }
                        Key.DirectionRight -> {
                            seekBy(30_000L)
                            true
                        }
                        Key.DirectionUp -> {
                            showDrawer = true
                            true
                        }
                        Key.DirectionDown -> {
                            revealControls()
                            true
                        }
                        Key.Menu -> {
                            openDanmakuSearch()
                            true
                        }
                        else -> false
                    }
                }
            }
            .background(
                Brush.linearGradient(
                    listOf(
                        MyTvColors.PlayerGradStart,
                        MyTvColors.PlayerGradMid,
                        MyTvColors.PlayerGradEnd,
                    ),
                ),
            ),
    ) {
        // 视频画面层
        val hasVideo = cloudFilePath != null || directPlayUrl != null
        if (hasVideo) {
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        player = exoPlayer
                        useController = false
                    }
                },
                modifier = Modifier.fillMaxSize(),
            )
        }

        // 加载/错误覆盖层
        when (val state = uiState) {
            is PlayerUiState.Resolving -> CenteredMessage("正在获取播放地址…")
            is PlayerUiState.Error -> CenteredMessage(state.message, isError = true, onRetry = onBack)
            else -> Unit
        }

        if (playbackError != null && uiState !is PlayerUiState.Resolving && uiState !is PlayerUiState.Error) {
            CenteredMessage(playbackError!!, isError = true, onRetry = onBack)
        }

        if (isBuffering && playbackError == null && uiState !is PlayerUiState.Resolving && uiState !is PlayerUiState.Error) {
            CenteredMessage("缓冲中…")
        }

        // ---- Phase 2: 网络弹幕层 ----
        DanmakuOverlay(
            items = danmakuItems,
            currentPositionMs = positionMs.toLong(),
            isPlaying = isPlaying,
            config = DanmakuDisplayConfig(
                enabled = danmakuSettings.enabled,
                fontSize = danmakuSettings.fontSize,
                opacity = danmakuSettings.opacity,
                offsetSec = danmakuSettings.offsetSec,
                density = danmakuSettings.density,
            ),
        )

        // 底部控制条
        AnimatedVisibility(
            visible = !showDrawer && !showDanmakuSearch && showControls && hasVideo,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            PlayerControls(
                title = title,
                subtitle = subtitle,
                isPlaying = isPlaying,
                positionMs = positionMs,
                durationMs = durationMs,
                danmakuStatus = danmakuStatusText(danmakuLoadState),
                onTogglePlay = {
                    if (isPlaying) playerHolder.pause() else playerHolder.resume()
                    revealControls()
                },
                onSeekBack = { seekBy(-30_000L) },
                onSeekForward = { seekBy(30_000L) },
                hasNextEpisode = hasNextEpisode,
                onNext = ::playNextEpisode,
                onOpenDrawer = {
                    showDrawer = true
                    controlsActivity++
                },
                onSearchDanmaku = {
                    openDanmakuSearch()
                },
            )
        }

        // 弹幕设置抽屉
        AnimatedVisibility(
            visible = showDrawer,
            enter = slideInHorizontally { it } + fadeIn(),
            exit = slideOutHorizontally { it } + fadeOut(),
            modifier = Modifier.align(Alignment.CenterEnd),
        ) {
            DanmakuDrawer(
                settings = danmakuSettings,
                loadState = danmakuLoadState,
                onSettingsChange = { newSettings ->
                    danmakuSettings = newSettings
                    danmakuSettingsStore.save(newSettings)
                },
                onClose = { showDrawer = false },
                onSearchDanmaku = {
                    showDrawer = false
                    openDanmakuSearch()
                },
                onRematch = {
                    if (fileName != null) {
                        danmakuController.configure(danmakuSettings.baseUrl)
                        scope.launch { danmakuController.autoMatch(fileName) }
                    }
                },
            )
        }

        // 弹幕搜索覆盖层
        if (showDanmakuSearch) {
            DanmakuSearchOverlay(
                controller = danmakuController,
                initialKeyword = item.danmakuSearchKeyword(fileName),
                isEpisode = item.mediaType == com.mytv.core.model.MediaType.EPISODE,
                onEpisodeSelected = { episodeId ->
                    scope.launch { danmakuController.loadComments(episodeId) }
                },
                onClose = { showDanmakuSearch = false },
            )
        }
    }
}

private val danmakuEpisodeSuffix = Regex(
    "(?:[._\\-\\s]+S\\d{1,2}E\\d{1,3}|\\s*第\\s*\\d+\\s*集).*$",
    RegexOption.IGNORE_CASE,
)
private val danmakuYearSuffix = Regex("\\s+(?:19|20)\\d{2}$")
private val danmakuFileExtension = Regex("\\.(?:mkv|mp4|avi|mov|webm|m4v|ts|m2ts)$", RegexOption.IGNORE_CASE)

private fun MediaItem.danmakuSearchKeyword(fileName: String?): String {
    val source = tvShowTitle.ifBlank { fileName ?: title }.trim()
    val simplified = source
        .replace(danmakuFileExtension, "")
        .replace(danmakuEpisodeSuffix, "")
        .replace(danmakuYearSuffix, "")
        .trim(' ', '.', '-', '_')
    return simplified.ifBlank { source }
}

/** 弹幕状态文案。 */
private fun danmakuStatusText(state: DanmakuLoadState): String = when (state) {
    DanmakuLoadState.Idle -> "弹幕：未加载"
    DanmakuLoadState.Matching -> "弹幕：匹配中…"
    DanmakuLoadState.LoadingComments -> "弹幕：加载中…"
    is DanmakuLoadState.Ready -> "弹幕：${state.count}条"
    DanmakuLoadState.Empty -> "弹幕：无"
    is DanmakuLoadState.Error -> "弹幕：错误"
}

/** 底部控制条。 */
@Composable
private fun PlayerControls(
    title: String,
    subtitle: String,
    isPlaying: Boolean,
    positionMs: Float,
    durationMs: Float,
    danmakuStatus: String,
    onTogglePlay: () -> Unit,
    onSeekBack: () -> Unit,
    onSeekForward: () -> Unit,
    hasNextEpisode: Boolean,
    onNext: () -> Unit,
    onOpenDrawer: () -> Unit,
    onSearchDanmaku: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val pauseFocus = remember { FocusRequester() }
    val progress = if (durationMs > 0) (positionMs / durationMs).coerceIn(0f, 1f) else 0f

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(MyTvColors.ControlsBg, RoundedCornerShape(topStart = 10.dp, topEnd = 10.dp))
            .border(1.dp, MyTvColors.ControlsBorder, RoundedCornerShape(topStart = 10.dp, topEnd = 10.dp))
            .padding(horizontal = 24.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "$title ${if (subtitle.isNotBlank()) "· $subtitle" else ""} · $danmakuStatus",
                color = Color.White,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = "${formatTime(positionMs.toLong())} / ${formatTime(durationMs.toLong())}",
                color = MyTvColors.TextMuted,
                style = MaterialTheme.typography.bodySmall,
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .background(MyTvColors.SeekTrack, RoundedCornerShape(3.dp)),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(progress)
                    .height(6.dp)
                    .background(Color.White, RoundedCornerShape(3.dp)),
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SecondaryActionButton(
                text = if (isPlaying) "暂停" else "播放",
                onClick = onTogglePlay,
                modifier = Modifier.focusRequester(pauseFocus),
            )
            SecondaryActionButton("-30s", onClick = onSeekBack)
            SecondaryActionButton("+30s", onClick = onSeekForward)
            SecondaryActionButton("下一集", onClick = onNext, enabled = hasNextEpisode)
            SecondaryActionButton("弹幕", onClick = onOpenDrawer)
            SecondaryActionButton("搜索弹幕", onClick = onSearchDanmaku)
        }
    }
    LaunchedEffect(Unit) { pauseFocus.requestFocus() }
}

/** 弹幕设置抽屉（线框 #danmu）：带持久化。 */
@Composable
private fun DanmakuDrawer(
    settings: DanmakuSettings,
    loadState: DanmakuLoadState,
    onSettingsChange: (DanmakuSettings) -> Unit,
    onClose: () -> Unit,
    onSearchDanmaku: () -> Unit,
    onRematch: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxHeight()
            .width(720.dp)
            .background(MyTvColors.DrawerBg)
            .padding(horizontal = 24.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("弹幕设置", color = Color.White, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
            SecondaryActionButton("关闭", onClick = onClose)
        }

        // 弹幕状态
        DrawerRow("状态") {
            Text(danmakuStatusText(loadState), color = MyTvColors.TextMuted, style = MaterialTheme.typography.bodySmall)
        }

        DrawerRow("启用弹幕") {
            Chip(text = if (settings.enabled) "开" else "关", selected = settings.enabled, onClick = {
                onSettingsChange(settings.copy(enabled = !settings.enabled))
            })
        }
        DrawerRow("自动匹配") {
            Chip(text = if (settings.autoMatch) "开" else "关", selected = settings.autoMatch, onClick = {
                onSettingsChange(settings.copy(autoMatch = !settings.autoMatch))
            })
        }
        DrawerRow("字号") {
            Stepper(value = "${settings.fontSize}", onMinus = {
                onSettingsChange(settings.copy(fontSize = (settings.fontSize - 2).coerceAtLeast(16)))
            }, onPlus = {
                onSettingsChange(settings.copy(fontSize = (settings.fontSize + 2).coerceAtMost(72)))
            })
        }
        DrawerRow("透明") {
            Stepper(value = "${settings.opacity}%", onMinus = {
                onSettingsChange(settings.copy(opacity = (settings.opacity - 5).coerceAtLeast(0)))
            }, onPlus = {
                onSettingsChange(settings.copy(opacity = (settings.opacity + 5).coerceAtMost(100)))
            })
        }
        DrawerRow("偏移秒") {
            Stepper(value = "${settings.offsetSec}", onMinus = {
                onSettingsChange(settings.copy(offsetSec = settings.offsetSec - 1))
            }, onPlus = {
                onSettingsChange(settings.copy(offsetSec = settings.offsetSec + 1))
            })
        }
        DrawerRow("密度") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("低", "中", "高").forEach { level ->
                    Chip(text = level, selected = level == settings.density, onClick = {
                        onSettingsChange(settings.copy(density = level))
                    })
                }
            }
        }

        Spacer(Modifier.weight(1f))

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            SecondaryActionButton("重新匹配", onClick = onRematch)
            PrimaryActionButton("搜索弹幕", onClick = onSearchDanmaku)
        }
    }
}

@Composable
private fun DrawerRow(
    label: String,
    content: @Composable () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RowLabel(label, Modifier.weight(1f))
        content()
    }
}

@Composable
private fun Stepper(
    value: String,
    onMinus: () -> Unit,
    onPlus: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        SecondaryActionButton("−", onClick = onMinus)
        Text(value, color = Color.White, modifier = Modifier.width(56.dp), style = MaterialTheme.typography.bodyMedium)
        SecondaryActionButton("+", onClick = onPlus)
    }
}

@Composable
private fun CenteredMessage(
    text: String,
    isError: Boolean = false,
    onRetry: (() -> Unit)? = null,
) {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(text, color = if (isError) MyTvColors.Danger else MyTvColors.TextMuted)
            if (onRetry != null) {
                SecondaryActionButton("返回", onClick = onRetry)
            }
        }
    }
}

/** 将 ExoPlayer 的解码/网络错误转换为电视端可理解的提示。 */
private fun playbackErrorMessage(error: PlaybackException): String {
    val details = buildString {
        var cause: Throwable? = error
        while (cause != null) {
            append(cause.toString()).append('\n')
            cause = cause.cause
        }
    }.lowercase()

    return if (
        "decoder" in details ||
            "mediacodec" in details ||
            "no_exceeds_capabilities" in details ||
            "hevc" in details ||
            "hvc1" in details
    ) {
        "播放失败：当前设备不支持此视频编码或格式（可能是 HEVC/H.265 10-bit）。请尝试其他版本，或使用支持该格式的播放器。"
    } else {
        "播放失败：请检查网络连接或文件是否可用。"
    }
}

private fun formatTime(ms: Long): String {
    if (ms <= 0) return "00:00"
    val totalSec = ms / 1000
    val h = totalSec / 3600
    val m = (totalSec % 3600) / 60
    val s = totalSec % 60
    return if (h > 0) {
        "%d:%02d:%02d".format(h, m, s)
    } else {
        "%02d:%02d".format(m, s)
    }
}

/** 播放进度引用：onDispose 时读取最新 position / duration。 */
private class PlayerSaveRef {
    var pos: Long = 0L
    var dur: Long = 0L
    private var counter = 0

    /** 每 20 次调用（500ms * 20 = 10s）返回 true。 */
    fun tick(): Boolean {
        counter++
        if (counter >= 20) {
            counter = 0
            return true
        }
        return false
    }
}
