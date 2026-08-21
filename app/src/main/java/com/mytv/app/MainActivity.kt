@file:OptIn(ExperimentalTvMaterial3Api::class)

package com.mytv.app

import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.mytv.core.datastore.MediaMatcherConfig
import com.mytv.core.datastore.MediaMatcherConfigStore
import com.mytv.core.datastore.ConfigWebServer
import com.mytv.core.datastore.DialServer
import com.mytv.core.datastore.SavedServerConfig
import com.mytv.core.datastore.ServerConfigStore
import com.mytv.core.datastore.TmdbConfig
import com.mytv.core.datastore.TmdbConfigStore
import com.mytv.core.database.AppDatabase
import com.mytv.core.database.toMediaItem
import com.mytv.core.designsystem.MyTvColorScheme
import com.mytv.core.designsystem.MyTvColors
import com.mytv.core.designsystem.SidebarNavItem
import com.mytv.core.model.MediaItem
import com.mytv.core.model.MediaType
import com.mytv.core.model.StorageConfig
import com.mytv.feature.home.HomeScreen
import com.mytv.feature.library.FileBrowserScreen
import com.mytv.feature.library.LibraryViewModel
import com.mytv.feature.library.MediaLibraryScreen
import com.mytv.feature.library.MovieDetailScreen
import com.mytv.feature.library.ShowDetailScreen
import com.mytv.feature.library.TmdbMatchScreen
import com.mytv.feature.player.PlayerScreen
import com.mytv.feature.settings.ServerSetupScreen
import com.mytv.feature.settings.SettingsScreen
import kotlinx.coroutines.launch

enum class TvDestination(val label: String) {
    HOME("首页"),
    MOVIES("电影"),
    TV_SHOWS("剧集"),
    FILES("文件"),
    SETTINGS("设置"),
}

@OptIn(ExperimentalTvMaterial3Api::class)
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 局域网服务端口随 App 启动常驻：DIAL 设备发现 + 投屏端点随时可用；
        // 网页配置读写仍需在设置中开启 PIN 会话
        DialServer.start(applicationContext)
        ConfigWebServer.start(applicationContext)
        setContent {
            MaterialTheme(colorScheme = MyTvColorScheme) {
                val context = LocalContext.current
                val startScreen = remember(context) {
                    val config = ServerConfigStore(context).load()
                    if (config?.baseUrl.isNullOrBlank()) Screen.ServerSetup else Screen.Home
                }
                val navigator = remember { AppNavigator(startScreen) }

                BackHandler {
                    navigator.onBackPressed(onExit = { finish() })
                }

                val screen = navigator.current

                // 共享数据库 / LibraryViewModel（PlayerScreen 进度回写 + MainScaffold 数据源）
                val scope = rememberCoroutineScope()
                val database = remember { AppDatabase.getInstance(context) }
                val libraryViewModel = remember { LibraryViewModel(database.mediaDao()) }

                // 投屏监听：收到投屏请求时跳转播放器（已在播放则切换内容）
                val mainHandler = remember { Handler(Looper.getMainLooper()) }
                DisposableEffect(navigator) {
                    ConfigWebServer.onCastRequested = { url, title ->
                        mainHandler.post {
                            val target = Screen.Player(
                                item = MediaItem(id = url, title = title, playPath = url),
                                fileName = title.ifBlank { null },
                                filePath = null,
                            )
                            if (navigator.current is Screen.Player) navigator.replace(target) else navigator.navigate(target)
                        }
                    }
                    onDispose { ConfigWebServer.onCastRequested = null }
                }

                when (screen) {
                    // 全屏页：无侧栏
                    is Screen.Player -> {
                        val nextEpisode by libraryViewModel.nextEpisode(screen.item).collectAsState(initial = null)
                        PlayerScreen(
                            item = screen.item,
                            fileName = screen.fileName,
                            filePath = screen.filePath,
                            onBack = { navigator.back() },
                            onOpenDanmakuSearch = {
                                navigator.navigate(Screen.TmdbMatch(screen.fileName ?: screen.item.title))
                            },
                            hasNextEpisode = nextEpisode != null,
                            onNext = {
                                nextEpisode?.let { episode ->
                                    navigator.replace(episode.toPlayerScreen())
                                }
                            },
                            onSavePosition = { pos, dur ->
                                scope.launch {
                                    libraryViewModel.updatePlayPosition(screen.item.id, pos, dur)
                                }
                            },
                        )
                    }
                    Screen.ServerSetup -> ServerSetupScreen(
                        onDone = { navigator.resetToHome() },
                        isFirstRun = navigator.stack.size == 1,
                    )
                    is Screen.TmdbMatch -> TmdbMatchScreen(
                        fileName = screen.fileName,
                        mediaId = screen.mediaId,
                        onBack = { navigator.back() },
                        // 绑定可能改变条目类型（剧集库↔电影库），返回两层回到库列表由 Flow 刷新
                        onBound = {
                            navigator.back()
                            navigator.back()
                        },
                    )
                    // 带侧栏页
                    else -> MainScaffold(
                        navigator = navigator,
                        screen = screen,
                        libraryViewModel = libraryViewModel,
                    )
                }
            }
        }
    }

    override fun onDestroy() {
        ConfigWebServer.shutdown()
        DialServer.stop()
        super.onDestroy()
    }
}

/** 左侧导航 + 内容区（对齐线框 .tv 两栏结构）。 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun MainScaffold(
    navigator: AppNavigator,
    screen: Screen,
    libraryViewModel: LibraryViewModel,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    // ---- Phase 3: Room + Scanner ----
    val configStore = remember(context) { ServerConfigStore(context) }
    val tmdbStore = remember(context) { TmdbConfigStore(context) }
    val matcherStore = remember(context) { MediaMatcherConfigStore(context) }
    val tmdbConfig = remember(context) { tmdbStore.load() }
    val matcherConfig = remember(context) { matcherStore.load() }

    val continueWatching by libraryViewModel.continueWatching.collectAsState(initial = emptyList())
    val allMedia by libraryViewModel.allMedia.collectAsState(initial = emptyList())
    val movies by libraryViewModel.movies.collectAsState(initial = emptyList())
    val tvShows by libraryViewModel.tvShows.collectAsState(initial = emptyList())
    val scanProgress by libraryViewModel.scanProgress.collectAsState()
    val unmatchedCount by libraryViewModel.unmatchedCount.collectAsState(initial = 0)

    val activeTab = screen.sidebarTab()

    Row(
        modifier = Modifier
            .fillMaxSize()
            .background(MyTvColors.Background),
    ) {
        // 侧栏（线框 .side：#121216 底 + 右边框）
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .width(96.dp)
                .background(MyTvColors.Sidebar)
                .padding(horizontal = 10.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = "MY TV",
                color = Color.White,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(start = 4.dp, bottom = 14.dp),
            )
            TvDestination.values().forEach { destination ->
                SidebarNavItem(
                    label = destination.label,
                    selected = activeTab == destination,
                    onClick = {
                        navigator.switchTab(
                            when (destination) {
                                TvDestination.HOME -> Screen.Home
                                TvDestination.MOVIES -> Screen.Library(MediaType.MOVIE)
                                TvDestination.TV_SHOWS -> Screen.Library(MediaType.TV_SHOW)
                                TvDestination.FILES -> Screen.Files
                                TvDestination.SETTINGS -> Screen.Settings
                            },
                        )
                    },
                )
            }
            Spacer(Modifier.weight(1f))
            Text(
                text = "OpenList + TMDB\n+ 网络弹幕",
                color = MyTvColors.TextMuted,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(start = 4.dp),
            )
        }

        // 内容区
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp, vertical = 12.dp),
        ) {
            when (screen) {
                Screen.Home -> HomeScreen(
                    continueWatching = continueWatching,
                    recentAdded = allMedia,
                    movieCount = movies.size,
                    tvShowCount = tvShows.size,
                    onMediaClick = { navigator.navigate(it.toDetailScreen()) },
                    onOpenMovies = { navigator.switchTab(Screen.Library(MediaType.MOVIE)) },
                    onOpenShows = { navigator.switchTab(Screen.Library(MediaType.TV_SHOW)) },
                    onOpenFiles = { navigator.switchTab(Screen.Files) },
                    onOpenSettings = { navigator.switchTab(Screen.Settings) },
                )
                is Screen.Library -> when (screen.mediaType) {
                    MediaType.MOVIE -> MediaLibraryScreen(
                        title = "电影库",
                        mediaType = MediaType.MOVIE,
                        items = movies,
                        onMediaClick = { navigator.navigate(Screen.MovieDetail(it)) },
                    )
                    else -> MediaLibraryScreen(
                        title = "剧集库",
                        mediaType = MediaType.TV_SHOW,
                        items = tvShows,
                        onMediaClick = { navigator.navigate(Screen.ShowDetail(it)) },
                    )
                }
                is Screen.MovieDetail -> {
                    val versions by libraryViewModel.movieVersions(screen.item).collectAsState(initial = emptyList())
                    MovieDetailScreen(
                        item = screen.item,
                        versions = versions,
                        onBack = { navigator.back() },
                        onPlay = { version -> navigator.navigate(version.toPlayerScreen()) },
                        onRematch = { navigator.navigate(Screen.TmdbMatch(screen.item.playPath.substringAfterLast('/').ifBlank { screen.item.title }, screen.item.id)) },
                    )
                }
                is Screen.ShowDetail -> {
                    val episodes by libraryViewModel.episodesOf(screen.item).collectAsState(initial = emptyList())
                    ShowDetailScreen(
                        item = screen.item,
                        episodes = episodes,
                        onBack = { navigator.back() },
                        onPlay = { navigator.navigate(screen.item.toPlayerScreen()) },
                        onPlayEpisode = { episode -> navigator.navigate(episode.toPlayerScreen()) },
                        onRematch = { navigator.navigate(Screen.TmdbMatch(screen.item.playPath.substringAfterLast('/').ifBlank { screen.item.title }, screen.item.id)) },
                    )
                }
                Screen.Files -> FileBrowserScreen(
                    onPlayFile = { name, path ->
                        navigator.navigate(
                            Screen.Player(
                                item = com.mytv.core.model.MediaItem(id = path, title = name, playPath = ""),
                                fileName = name,
                                filePath = path,
                            ),
                        )
                    },
                    onOpenSettings = { navigator.switchTab(Screen.Settings) },
                )
                Screen.Settings -> SettingsScreen(
                    onOpenSetup = { navigator.navigate(Screen.ServerSetup) },
                    onScanLibrary = {
                        scope.launch {
                            val latestServer = configStore.load()
                            val latestMatcher = matcherStore.load()
                            if (latestServer != null) {
                                libraryViewModel.startScan(
                                    config = StorageConfig(
                                        baseUrl = latestServer.baseUrl,
                                        username = latestServer.username,
                                        password = latestServer.password,
                                    ),
                                    rootPath = latestServer.rootPath,
                                    tmdbApiKey = tmdbStore.load().apiKey,
                                    forceRescan = false,
                                    matcherUrl = latestMatcher.url,
                                )
                            }
                        }
                    },
                    onForceRescan = {
                        scope.launch {
                            val latestServer = configStore.load()
                            val latestMatcher = matcherStore.load()
                            if (latestServer != null) {
                                libraryViewModel.startScan(
                                    config = StorageConfig(
                                        baseUrl = latestServer.baseUrl,
                                        username = latestServer.username,
                                        password = latestServer.password,
                                    ),
                                    rootPath = latestServer.rootPath,
                                    tmdbApiKey = tmdbStore.load().apiKey,
                                    forceRescan = true,
                                    matcherUrl = latestMatcher.url,
                                )
                            }
                        }
                    },
                    onStopScan = { libraryViewModel.stopScan() },
                    scanProgress = scanProgress,
                    unmatchedCount = unmatchedCount,
                    onOpenUnmatched = { navigator.switchTab(Screen.Library(MediaType.MOVIE)) },
                    tmdbApiKey = tmdbConfig.apiKey,
                    onSaveTmdbKey = { key ->
                        tmdbStore.save(TmdbConfig(apiKey = key, language = tmdbConfig.language))
                    },
                    matcherUrl = matcherConfig.url,
                    onSaveMatcherUrl = { u ->
                        matcherStore.save(MediaMatcherConfig(url = u))
                    },
                )
                else -> Unit
            }
        }
    }
}

private fun MediaItem.toPlayerScreen(): Screen.Player {
    val isDirectUrl = playPath.startsWith("http://", ignoreCase = true) ||
        playPath.startsWith("https://", ignoreCase = true)
    return Screen.Player(
        item = this,
        fileName = title,
        filePath = playPath.takeIf { it.isNotBlank() && !isDirectUrl },
    )
}

private fun MediaItem.toDetailScreen(): Screen = when (mediaType) {
    MediaType.TV_SHOW, MediaType.EPISODE -> Screen.ShowDetail(this)
    else -> Screen.MovieDetail(this)
}
