@file:OptIn(ExperimentalTvMaterial3Api::class)

package com.mytv.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.mytv.core.datastore.ConfigWebServer
import com.mytv.core.datastore.DanmakuSettingsStore
import com.mytv.core.datastore.MediaMatcherConfig
import com.mytv.core.datastore.MediaMatcherConfigStore
import com.mytv.core.datastore.PlaybackSettingsStore
import com.mytv.core.datastore.SavedServerConfig
import com.mytv.core.datastore.ServerConfigStore
import com.mytv.core.datastore.TmdbConfig
import com.mytv.core.datastore.TmdbConfigStore
import com.mytv.core.designsystem.MyTvColors
import com.mytv.core.designsystem.PrimaryActionButton
import com.mytv.core.designsystem.RowLabel
import com.mytv.core.designsystem.SecondaryActionButton
import com.mytv.core.designsystem.SidebarNavItem
import com.mytv.core.model.ScanProgress
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val DANMAKU_REQUEST_TIMEOUT_MS = 30_000

enum class SettingsSection(val title: String) {
    OPEN_LIST("OpenList"),
    LIBRARY("媒体库"),
    MATCHER("刮削服务"),
    TMDB("TMDB"),
    DANMAKU("弹幕"),
    PLAYBACK("播放"),
    HELP("帮助"),
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun TvInputField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    fieldModifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        Text(
            text = label,
            color = MyTvColors.TextMuted,
            style = MaterialTheme.typography.labelMedium,
        )
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            textStyle = TextStyle(color = Color.White),
            cursorBrush = SolidColor(Color.White),
            modifier = fieldModifier
                .fillMaxWidth()
                .height(52.dp)
                .background(MyTvColors.Surface2, RoundedCornerShape(6.dp))
                .border(1.dp, MyTvColors.Border, RoundedCornerShape(6.dp))
                .padding(horizontal = 12.dp, vertical = 14.dp),
        )
    }
}

/**
 * 设置（ui-wireframes-v1.html #settings-openlist / #settings-media）：
 * 次级左栏六分区 + 右侧内容区。
 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun SettingsScreen(
    onOpenSetup: () -> Unit = {},
    onScanLibrary: () -> Unit = {},
    scanProgress: ScanProgress = ScanProgress(),
    unmatchedCount: Int = 0,
    onOpenUnmatched: () -> Unit = {},
    onForceRescan: () -> Unit = {},
    onStopScan: () -> Unit = {},
    tmdbApiKey: String = "",
    onSaveTmdbKey: (String) -> Unit = {},
    matcherUrl: String = "",
    onSaveMatcherUrl: (String) -> Unit = {},
    viewModel: SettingsViewModel = remember { SettingsViewModel() },
) {
    var selectedSection by remember { mutableStateOf(SettingsSection.OPEN_LIST) }

    Row(
        modifier = Modifier
            .fillMaxSize()
            .background(MyTvColors.Background)
            .padding(horizontal = 8.dp, vertical = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // 次级左栏（对齐线框设置页左栏）
        Column(
            modifier = Modifier.width(104.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                "设置",
                color = MyTvColors.TextPrimary,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(start = 4.dp, bottom = 10.dp),
            )
            SettingsSection.values().forEach { section ->
                SidebarNavItem(
                    label = section.title,
                    selected = selectedSection == section,
                    onClick = { selectedSection = section },
                )
            }
        }

        when (selectedSection) {
            SettingsSection.OPEN_LIST -> OpenListSettings(viewModel, onOpenSetup)
            SettingsSection.LIBRARY -> LibrarySettings(
                onScan = onScanLibrary,
                onForceRescan = onForceRescan,
                onStopScan = onStopScan,
                progress = scanProgress,
                unmatchedCount = unmatchedCount,
                onOpenUnmatched = onOpenUnmatched,
            )
            SettingsSection.TMDB -> TmdbSettings(
                apiKey = tmdbApiKey,
                onSave = onSaveTmdbKey,
            )
            SettingsSection.MATCHER -> MatcherSettings(
                url = matcherUrl,
                onSave = onSaveMatcherUrl,
            )
            SettingsSection.DANMAKU -> DanmakuSettingsContent()
            SettingsSection.PLAYBACK -> PlaybackSettingsContent()
            SettingsSection.HELP -> PlaceholderSettings(
                title = "帮助",
                lines = listOf(
                    "MyTV v1.0.0",
                    "OpenList + TMDB + 网络弹幕",
                    "查看更新日志",
                    "文档与二维码",
                    "重置全部设置（需要确认）",
                ),
            )
        }
    }
}

/** OpenList 分区：信息展示 + 编辑 / 重新登录 / 删除（对齐线框 #settings-openlist）。 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun OpenListSettings(
    viewModel: SettingsViewModel,
    onOpenSetup: () -> Unit,
) {
    val context = LocalContext.current
    val configStore = remember(context) { ServerConfigStore(context) }
    var savedConfig by remember { mutableStateOf(configStore.load()) }
    var editing by remember { mutableStateOf(savedConfig == null) }
    var baseUrl by remember { mutableStateOf(savedConfig?.baseUrl.orEmpty()) }
    var username by remember { mutableStateOf(savedConfig?.username.orEmpty()) }
    var password by remember { mutableStateOf(savedConfig?.password.orEmpty()) }
    var rootPath by remember { mutableStateOf(savedConfig?.rootPath ?: "/") }
    var saveMessage by remember { mutableStateOf("") }
    val uiState by viewModel.uiState.collectAsState()
    val scope = rememberCoroutineScope()
    val firstFocus = remember { FocusRequester() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("OpenList", color = MyTvColors.TextPrimary, style = MaterialTheme.typography.headlineSmall)
        RowLabel(if (savedConfig == null) "尚未配置服务器，请先连接。" else "当前已连接的 OpenList 服务器。")

        if (editing) {
            // 编辑表单
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                TvInputField(
                    value = baseUrl,
                    onValueChange = { baseUrl = it },
                    label = "服务器地址",
                    modifier = Modifier.weight(1f),
                    fieldModifier = if (editing) Modifier.focusRequester(firstFocus) else Modifier,
                )
                TvInputField(
                    value = rootPath,
                    onValueChange = { rootPath = it },
                    label = "默认路径",
                    modifier = Modifier.width(220.dp),
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                TvInputField(
                    value = username,
                    onValueChange = { username = it },
                    label = "用户名",
                    modifier = Modifier.weight(1f),
                )
                TvInputField(
                    value = password,
                    onValueChange = { password = it },
                    label = "密码",
                    modifier = Modifier.weight(1f),
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                PrimaryActionButton(
                    "保存服务器",
                    onClick = {
                        val normalizedBaseUrl = baseUrl.trim().trimEnd('/')
                        val normalizedRootPath = rootPath.trim().ifBlank { "/" }
                        configStore.save(
                            SavedServerConfig(
                                baseUrl = normalizedBaseUrl,
                                rootPath = normalizedRootPath,
                                username = username,
                                password = password,
                            ),
                        )
                        baseUrl = normalizedBaseUrl
                        rootPath = normalizedRootPath
                        saveMessage = "服务器配置已保存"
                        editing = false
                    },
                )
                SecondaryActionButton("测试连接", onClick = {
                    scope.launch { viewModel.testConnection(baseUrl, username, password, rootPath) }
                }, enabled = uiState !is SettingsUiState.Loading)
                SecondaryActionButton("取消", onClick = { editing = false })
            }
        } else {
            // 信息展示（线框 #settings-openlist）
            SettingsInfoRow("服务器", savedConfig?.baseUrl ?: "-")
            SettingsInfoRow("用户名", savedConfig?.username?.ifBlank { "-" } ?: "-")
            SettingsInfoRow("默认路径", savedConfig?.rootPath ?: "-")
            Spacer(Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                SecondaryActionButton(
                    "编辑",
                    onClick = { editing = true },
                    modifier = if (savedConfig != null) Modifier.focusRequester(firstFocus) else Modifier,
                )
                SecondaryActionButton("重新登录", onClick = {
                    scope.launch { viewModel.testConnection(baseUrl, username, password, rootPath) }
                })
                SecondaryActionButton("刷新网页配置", onClick = {
                    savedConfig = configStore.load()
                    savedConfig?.let {
                        baseUrl = it.baseUrl
                        username = it.username
                        password = it.password
                        rootPath = it.rootPath
                    }
                    saveMessage = "已读取网页保存的配置"
                })
                SecondaryActionButton(
                    "删除服务器",
                    onClick = {
                        configStore.clear()
                        editing = true
                    },
                    borderColor = MyTvColors.Danger,
                    textColor = MyTvColors.Danger,
                )
            }
            PrimaryActionButton("连接向导", onClick = onOpenSetup)
        }

        WebConfigPanel()
        if (saveMessage.isNotBlank()) {
            Text(saveMessage, color = MyTvColors.Ok)
        }

        when (val state = uiState) {
            SettingsUiState.Idle -> RowLabel(if (editing) "填写信息后按 OK 测试连接。" else "状态：未测试")
            SettingsUiState.Loading -> RowLabel("正在登录并读取 $rootPath …")
            is SettingsUiState.Error -> Text(state.message, color = MyTvColors.Danger)
            is SettingsUiState.Success -> {
                RowLabel("状态：测试通过 · ${state.files.size} 项（${state.rootPath}）")
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    items(state.files.take(20)) { file ->
                        Text(
                            text = if (file.isDirectory) "文件夹  ${file.name}" else "文件  ${file.name}",
                            color = MyTvColors.TextMuted,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
        }
    }

    LaunchedEffect(Unit) { firstFocus.requestFocus() }
}

@Composable
private fun WebConfigPanel() {
    var revision by remember { mutableStateOf(0) }
    val running = remember(revision) { ConfigWebServer.isRunning() }
    val pin = remember(revision) { ConfigWebServer.currentPin() }
    var remaining by remember { mutableStateOf(ConfigWebServer.remainingText()) }

    LaunchedEffect(running, revision) {
        while (ConfigWebServer.isRunning()) {
            remaining = ConfigWebServer.remainingText()
            delay(1_000)
            if (!ConfigWebServer.isRunning()) {
                revision++
                break
            }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (!running) {
            RowLabel("网页配置默认关闭。开启后在电视上显示 PIN，10 分钟后自动关闭；投屏功能不受影响。")
            SecondaryActionButton(
                text = "开启网页配置",
                onClick = {
                    ConfigWebServer.openSession()
                    revision++
                },
            )
        } else {
            Text(
                "访问 PIN  ${pin ?: "------"}",
                color = MyTvColors.TextPrimary,
                style = MaterialTheme.typography.headlineSmall,
            )
            RowLabel("${ConfigWebServer.statusText()} · $remaining")
            SecondaryActionButton(
                text = "关闭网页配置",
                onClick = {
                    ConfigWebServer.stopSession()
                    revision++
                },
            )
        }
    }
}

@Composable
private fun SettingsInfoRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MyTvColors.Surface, RoundedCornerShape(6.dp))
            .border(1.dp, MyTvColors.Border, RoundedCornerShape(6.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RowLabel(label, Modifier.width(90.dp))
        Text(value, color = MyTvColors.TextPrimary)
    }
}

/** 媒体库分区（对齐线框 #settings-media）。 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun LibrarySettings(
    onScan: () -> Unit,
    onForceRescan: () -> Unit,
    onStopScan: () -> Unit,
    progress: ScanProgress,
    unmatchedCount: Int,
    onOpenUnmatched: () -> Unit,
) {
    val context = LocalContext.current
    val configStore = remember(context) { ServerConfigStore(context) }
    val savedConfig = remember(context) { configStore.load() }
    val rootPath = savedConfig?.rootPath ?: "/"

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("媒体库", color = MyTvColors.TextPrimary, style = MaterialTheme.typography.headlineSmall)
        RowLabel("根路径（来自 OpenList 设置）")

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(MyTvColors.Surface, RoundedCornerShape(6.dp))
                .border(1.dp, MyTvColors.Border, RoundedCornerShape(6.dp))
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(rootPath, color = MyTvColors.TextPrimary, modifier = Modifier.weight(1f))
            Text("扫描根", color = MyTvColors.Ok, style = MaterialTheme.typography.bodySmall)
        }

        Spacer(Modifier.height(4.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            PrimaryActionButton(
                text = if (progress.isScanning) "停止扫描" else "扫描媒体库",
                onClick = if (progress.isScanning) onStopScan else onScan,
                enabled = true,
            )
            SecondaryActionButton(
                text = if (progress.isScanning) "重扫中…" else "强制重扫",
                onClick = onForceRescan,
                enabled = !progress.isScanning,
            )
            SecondaryActionButton(
                text = "未识别 ($unmatchedCount)",
                onClick = onOpenUnmatched,
            )
        }

        if (progress.isScanning || progress.scanned > 0) {
            RowLabel(
                "进度：${progress.scanned}/${progress.total}" +
                    " · 匹配 ${progress.matched} · 失败 ${progress.failed}" +
                    if (progress.skippedMatched > 0) " · 跳过已匹配 ${progress.skippedMatched}" else "" +
                    if (progress.preserved > 0) " · 保留 ${progress.preserved}" else "" +
                    if (progress.currentFile.isNotBlank()) " · ${progress.currentFile}" else ""
            )
            RowLabel("强制重扫会重新按当前规则匹配已匹配项（保留手动绑定与播放进度），用于纠正旧规则导致的错误匹配。")
        }
    }
}

/** TMDB 分区：API Key 输入 + 保存。 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun TmdbSettings(
    apiKey: String,
    onSave: (String) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val tmdbStore = remember(context) { TmdbConfigStore(context) }
    val savedConfig = remember(context) { tmdbStore.load() }
    var key by remember(apiKey) { mutableStateOf(apiKey.ifBlank { savedConfig.apiKey }) }
    var saved by remember { mutableStateOf(false) }
    var testing by remember { mutableStateOf(false) }
    var testResult by remember { mutableStateOf<String?>(null) }
    val firstFocus = remember { FocusRequester() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("TMDB", color = MyTvColors.TextPrimary, style = MaterialTheme.typography.headlineSmall)
        RowLabel("TMDB API Key 用于刮削电影/剧集元数据。")

        TvInputField(
            value = key,
            onValueChange = { key = it; saved = false },
            label = "API Key (v3)",
            fieldModifier = Modifier.focusRequester(firstFocus),
        )

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            PrimaryActionButton(
                "保存",
                onClick = {
                    onSave(key.trim())
                    saved = true
                },
            )
            SecondaryActionButton(
                text = if (testing) "测试中…" else "测试连接",
                onClick = {
                    scope.launch {
                        testing = true
                        testResult = null
                        val url = "https://api.themoviedb.org/3/configuration?api_key=${key.trim()}"
                        val (code, _) = com.mytv.core.network.SimpleHttpClient.get(url)
                        testing = false
                        testResult = when (code) {
                            in 200..299 -> "✅ 连接成功"
                            401 -> "❌ API Key 无效 (401)"
                            else -> "❌ 失败 (HTTP $code)"
                        }
                    }
                },
                enabled = key.isNotBlank() && !testing,
            )
            SecondaryActionButton(
                text = "刷新网页配置",
                onClick = {
                    val latest = tmdbStore.load()
                    key = latest.apiKey
                    saved = false
                    testResult = "✅ 已读取网页保存的配置"
                },
            )
        }

        if (saved) {
            Text("已保存", color = MyTvColors.Ok)
        }
        testResult?.let {
            Text(it, color = if (it.startsWith("✅")) MyTvColors.Ok else MyTvColors.Danger)
        }
        RowLabel("语言：${savedConfig.language} · 去 themoviedb.org/settings/api 申请 Key")
    }

    LaunchedEffect(Unit) { firstFocus.requestFocus() }
}

/** 弹幕分区（对齐线框 #settings-danmu）：开关 + 服务器 + 测试弹幕源 + 字号/透明/偏移 + 清除匹配记忆。 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun DanmakuSettingsContent() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val store = remember(context) { DanmakuSettingsStore(context) }
    var settings by remember { mutableStateOf(store.load()) }
    var testing by remember { mutableStateOf(false) }
    var testResult by remember { mutableStateOf<String?>(null) }
    var clearHint by remember { mutableStateOf(false) }
    val officialUrl = "https://api.dandanplay.net"
    var customUrl by remember {
        mutableStateOf(settings.baseUrl.takeUnless { it.trimEnd('/') == officialUrl }.orEmpty())
    }
    var useOfficial by remember { mutableStateOf(settings.baseUrl.trimEnd('/') == officialUrl) }
    val firstFocus = remember { FocusRequester() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("弹幕", color = MyTvColors.TextPrimary, style = MaterialTheme.typography.headlineSmall)
        RowLabel("网络弹幕（DanDanPlay 协议），修改后立即保存生效。")

        SettingsToggleRow("启用网络弹幕", settings.enabled) {
            settings = settings.copy(enabled = !settings.enabled); store.save(settings)
        }
        SettingsToggleRow("开播自动匹配", settings.autoMatch) {
            settings = settings.copy(autoMatch = !settings.autoMatch); store.save(settings)
        }

        RowLabel("弹幕服务器")
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            com.mytv.core.designsystem.Chip(
                text = "弹弹官方",
                selected = useOfficial,
                onClick = {
                    useOfficial = true
                    settings = settings.copy(baseUrl = officialUrl)
                    store.save(settings)
                },
                modifier = Modifier.focusRequester(firstFocus),
            )
            com.mytv.core.designsystem.Chip(
                text = "自定义",
                selected = !useOfficial,
                onClick = {
                    useOfficial = false
                    settings = settings.copy(baseUrl = customUrl)
                    store.save(settings)
                },
            )
        }
        if (!useOfficial) {
            TvInputField(
                value = customUrl,
                onValueChange = {
                    customUrl = it
                    settings = settings.copy(baseUrl = it)
                    store.save(settings)
                },
                label = "自定义 URL",
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            SecondaryActionButton(
                text = if (testing) "测试中…" else "测试弹幕源",
                onClick = {
                    scope.launch {
                        testing = true
                        testResult = null
                        val url = settings.baseUrl.trim().trimEnd('/')
                        val (code, _) = com.mytv.core.network.SimpleHttpClient.get(
                            "$url/api/v2/search/anime?keyword=test",
                            timeoutMs = DANMAKU_REQUEST_TIMEOUT_MS,
                        )
                        testing = false
                        testResult = when {
                            code in 200..299 -> "✅ 弹幕源可用"
                            code <= 0 -> "❌ 无法连接（网络或地址错误）"
                            else -> "❌ 弹幕源异常 (HTTP $code)"
                        }
                    }
                },
                enabled = settings.baseUrl.isNotBlank() && !testing,
            )
            SecondaryActionButton(
                text = "刷新网页配置",
                onClick = {
                    settings = store.load()
                    useOfficial = settings.baseUrl.trimEnd('/') == officialUrl
                    customUrl = settings.baseUrl.takeUnless { useOfficial }.orEmpty()
                    testResult = "✅ 已读取网页保存的配置"
                },
            )
        }
        RowLabel(ConfigWebServer.statusText())
        testResult?.let {
            Text(it, color = if (it.startsWith("✅")) MyTvColors.Ok else MyTvColors.Danger)
        }

        RowLabel("默认显示")
        SettingsStepperRow("字号", "${settings.fontSize}",
            onMinus = { settings = settings.copy(fontSize = (settings.fontSize - 2).coerceAtLeast(16)); store.save(settings) },
            onPlus = { settings = settings.copy(fontSize = (settings.fontSize + 2).coerceAtMost(72)); store.save(settings) },
        )
        SettingsStepperRow("透明度", "${settings.opacity}%",
            onMinus = { settings = settings.copy(opacity = (settings.opacity - 5).coerceAtLeast(0)); store.save(settings) },
            onPlus = { settings = settings.copy(opacity = (settings.opacity + 5).coerceAtMost(100)); store.save(settings) },
        )
        SettingsStepperRow("偏移秒", "${settings.offsetSec}",
            onMinus = { settings = settings.copy(offsetSec = settings.offsetSec - 1); store.save(settings) },
            onPlus = { settings = settings.copy(offsetSec = settings.offsetSec + 1); store.save(settings) },
        )
        RowLabel("弹幕密度")
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            listOf("低", "中", "高").forEach { level ->
                com.mytv.core.designsystem.Chip(
                    text = level,
                    selected = level == settings.density,
                    onClick = { settings = settings.copy(density = level); store.save(settings) },
                )
            }
        }

        Spacer(Modifier.height(8.dp))
        SecondaryActionButton(
            text = "清除弹幕匹配记忆",
            onClick = { clearHint = true },
        )
        if (clearHint) {
            Text("当前版本匹配记忆不持久化，重启后自动重新匹配。", color = MyTvColors.TextMuted)
        }
    }

    LaunchedEffect(Unit) { firstFocus.requestFocus() }
}

/** 播放分区（对齐线框 #settings-playback）：字幕 / 编码 / 硬解 / 自动下一集 / 记忆位置。 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun PlaybackSettingsContent() {
    val context = LocalContext.current
    val store = remember(context) { PlaybackSettingsStore(context) }
    var settings by remember { mutableStateOf(store.load()) }
    val firstFocus = remember { FocusRequester() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("播放", color = MyTvColors.TextPrimary, style = MaterialTheme.typography.headlineSmall)
        RowLabel("播放行为设置，修改后立即保存生效。")

        RowLabel("默认字幕")
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            listOf("跟随音频", "关闭", "简体中文").forEach { option ->
                com.mytv.core.designsystem.Chip(
                    text = option,
                    selected = option == settings.defaultSubtitle,
                    onClick = { settings = settings.copy(defaultSubtitle = option); store.save(settings) },
                    modifier = if (option == settings.defaultSubtitle) Modifier.focusRequester(firstFocus) else Modifier,
                )
            }
        }

        RowLabel("外挂字幕编码")
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            listOf("UTF-8", "GBK", "GB18030").forEach { encoding ->
                com.mytv.core.designsystem.Chip(
                    text = encoding,
                    selected = encoding == settings.subtitleEncoding,
                    onClick = { settings = settings.copy(subtitleEncoding = encoding); store.save(settings) },
                )
            }
        }

        SettingsToggleRow("硬件解码", settings.hardwareDecode) {
            settings = settings.copy(hardwareDecode = !settings.hardwareDecode); store.save(settings)
        }
        SettingsToggleRow("自动下一集", settings.autoNext) {
            settings = settings.copy(autoNext = !settings.autoNext); store.save(settings)
        }
        SettingsToggleRow("记忆播放位置", settings.rememberPosition) {
            settings = settings.copy(rememberPosition = !settings.rememberPosition); store.save(settings)
        }
        RowLabel("自动下一集与记忆位置已接入播放器；字幕轨道设置将在外挂字幕支持后生效。")
    }

    LaunchedEffect(Unit) { firstFocus.requestFocus() }
}

/** 设置页通用开关行。 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun SettingsToggleRow(
    label: String,
    checked: Boolean,
    onToggle: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RowLabel(label, Modifier.weight(1f))
        com.mytv.core.designsystem.Chip(
            text = if (checked) "开" else "关",
            selected = checked,
            onClick = onToggle,
        )
    }
}

/** 设置页通用 stepper 行（− value +）。 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun SettingsStepperRow(
    label: String,
    value: String,
    onMinus: () -> Unit,
    onPlus: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RowLabel(label, Modifier.weight(1f))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SecondaryActionButton("−", onClick = onMinus)
            Text(value, color = MyTvColors.TextPrimary, modifier = Modifier.width(56.dp))
            SecondaryActionButton("+", onClick = onPlus)
        }
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun PlaceholderSettings(
    title: String,
    lines: List<String>,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(title, color = MyTvColors.TextPrimary, style = MaterialTheme.typography.headlineSmall)
        lines.forEach { line ->
            SecondaryActionButton(
                text = line,
                onClick = {},
                enabled = false,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        RowLabel("此页面已按 UI IA 预留，具体功能将在对应模块实现。")
    }
}

/** 刮削服务分区：MediaMatcher 服务地址输入 + 保存 + 测试。 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun MatcherSettings(
    url: String,
    onSave: (String) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val store = remember(context) { MediaMatcherConfigStore(context) }
    val saved = remember(context) { store.load() }
    var addr by remember(url) { mutableStateOf(url.ifBlank { saved.url }) }
    var savedFlag by remember { mutableStateOf(false) }
    var testing by remember { mutableStateOf(false) }
    var testResult by remember { mutableStateOf<String?>(null) }
    val firstFocus = remember { FocusRequester() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("刮削服务", color = MyTvColors.TextPrimary, style = MaterialTheme.typography.headlineSmall)
        RowLabel("MediaMatcher 服务地址，用于 AI 识别剧集/电影。留空则回退本地 TMDB 匹配。")

        TvInputField(
            value = addr,
            onValueChange = { addr = it; savedFlag = false },
            label = "服务地址 (如 http://192.168.1.100:8000)",
            fieldModifier = Modifier.focusRequester(firstFocus),
        )

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            PrimaryActionButton(
                "保存",
                onClick = {
                    onSave(addr.trim())
                    savedFlag = true
                },
            )
            SecondaryActionButton(
                text = if (testing) "测试中…" else "测试连接",
                onClick = {
                    scope.launch {
                        testing = true
                        testResult = null
                        val u = appendApiPath(addr, "api/health")
                        val (code, _) = com.mytv.core.network.SimpleHttpClient.get(u)
                        testing = false
                        testResult = when (code) {
                            in 200..299 -> "✅ 连接成功"
                            else -> "❌ 失败 (HTTP $code)"
                        }
                    }
                },
                enabled = addr.isNotBlank() && !testing,
            )
            SecondaryActionButton(
                text = "刷新网页配置",
                onClick = {
                    addr = store.load().url
                    savedFlag = false
                    testResult = "✅ 已读取网页保存的配置"
                },
            )
        }

        RowLabel(ConfigWebServer.statusText())
        if (savedFlag) {
            Text("已保存", color = MyTvColors.Ok)
        }
        testResult?.let {
            Text(it, color = if (it.startsWith("✅")) MyTvColors.Ok else MyTvColors.TextMuted)
        }
    }
}

/** 在查询参数（如 ?token=）之前追加 API 路径。 */
private fun appendApiPath(baseUrl: String, path: String): String {
    val normalized = baseUrl.trim()
    val base = normalized.substringBefore('?').trimEnd('/')
    val query = normalized.substringAfter('?', "")
    return "$base/${path.trimStart('/')}" + if (query.isBlank()) "" else "?$query"
}
