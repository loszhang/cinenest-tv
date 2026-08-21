@file:OptIn(ExperimentalTvMaterial3Api::class)

package com.mytv.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.mytv.core.datastore.ConfigWebServer
import com.mytv.core.datastore.SavedServerConfig
import com.mytv.core.datastore.ServerConfigStore
import com.mytv.core.designsystem.MyTvColors
import com.mytv.core.designsystem.PrimaryActionButton
import com.mytv.core.designsystem.SecondaryActionButton
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 连接向导（ui-wireframes-v1.html #setup，全屏）：
 * 优先支持「手机网页配置」（开启 PIN 会话），也可在电视上直接填写
 * 显示名称 / 服务器地址 / 用户名 / 密码 / 默认路径。
 * 测试连接通过前「保存并继续」置灰。
 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun ServerSetupScreen(
    onDone: () -> Unit,
    isFirstRun: Boolean = false,
) {
    val context = LocalContext.current
    val configStore = remember(context) { ServerConfigStore(context) }
    val savedConfig = remember(context) { configStore.load() }
    val viewModel = remember { SettingsViewModel() }
    val uiState by viewModel.uiState.collectAsState()
    val scope = rememberCoroutineScope()

    var displayName by remember { mutableStateOf("我的网盘") }
    var baseUrl by remember { mutableStateOf(savedConfig?.baseUrl.orEmpty()) }
    var username by remember { mutableStateOf(savedConfig?.username.orEmpty()) }
    var password by remember { mutableStateOf(savedConfig?.password.orEmpty()) }
    var rootPath by remember { mutableStateOf(savedConfig?.rootPath ?: "/") }
    var tested by remember { mutableStateOf(false) }

    fun markUntested() {
        tested = false
    }

    val addressFocus = remember { FocusRequester() }
    val scrollState = rememberScrollState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MyTvColors.Background)
            .verticalScroll(scrollState)
            .padding(horizontal = 96.dp, vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(0.dp),
    ) {
        Text(
            "连接 OpenList",
            color = MyTvColors.TextPrimary,
            style = MaterialTheme.typography.headlineMedium,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            if (isFirstRun) {
                "首次使用请连接 OpenList。可直接填写，或用手机网页配置更省事。"
            } else {
                "通过 OpenList 挂载你的网盘。可直接填写，或用手机网页配置。"
            },
            color = MyTvColors.TextMuted,
            style = MaterialTheme.typography.bodyMedium,
        )
        Spacer(Modifier.height(24.dp))

        // ---- 优先：手机网页配置 ----
        Column(modifier = Modifier.width(520.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                "用手机配置（推荐）",
                color = MyTvColors.TextPrimary,
                style = MaterialTheme.typography.titleMedium,
            )

            var webRevision by remember { mutableStateOf(0) }
            val webRunning = remember(webRevision) { ConfigWebServer.isRunning() }
            val webPin = remember(webRevision) { ConfigWebServer.currentPin() }
            var webRemaining by remember { mutableStateOf(ConfigWebServer.remainingText()) }

            LaunchedEffect(webRunning, webRevision) {
                while (ConfigWebServer.isRunning()) {
                    webRemaining = ConfigWebServer.remainingText()
                    delay(1_000)
                    if (!ConfigWebServer.isRunning()) {
                        webRevision++
                        break
                    }
                }
            }

            if (!webRunning) {
                Text(
                    "开启后在电视上显示 PIN，用手机浏览器访问本机地址填写 OpenList 信息；10 分钟自动关闭。",
                    color = MyTvColors.TextMuted,
                    style = MaterialTheme.typography.bodySmall,
                )
                SecondaryActionButton(
                    text = "开启网页配置",
                    onClick = {
                        ConfigWebServer.openSession()
                        webRevision++
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            } else {
                Text(
                    "访问 PIN  ${webPin ?: "------"}",
                    color = MyTvColors.TextPrimary,
                    style = MaterialTheme.typography.headlineSmall,
                )
                Text(
                    "${ConfigWebServer.statusText()} · $webRemaining",
                    color = MyTvColors.TextMuted,
                    style = MaterialTheme.typography.bodySmall,
                )
                Text(
                    "用手机浏览器访问上方地址，输入 PIN 后填写 OpenList 信息并保存，然后点下方按钮进入应用。",
                    color = MyTvColors.TextMuted,
                    style = MaterialTheme.typography.bodySmall,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    SecondaryActionButton(
                        text = "关闭",
                        onClick = {
                            ConfigWebServer.stopSession()
                            webRevision++
                        },
                        modifier = Modifier.weight(1f),
                    )
                    PrimaryActionButton(
                        text = "已配置完成，进入应用",
                        onClick = {
                            if (!configStore.load()?.baseUrl.isNullOrBlank()) {
                                onDone()
                            }
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        Spacer(Modifier.height(36.dp))
        Text(
            "或在电视上直接填写",
            color = MyTvColors.TextMuted,
            style = MaterialTheme.typography.titleMedium,
        )
        Spacer(Modifier.height(16.dp))

        Column(
            modifier = Modifier.width(520.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            TvInputField(
                value = displayName,
                onValueChange = { displayName = it },
                label = "显示名称",
            )
            TvInputField(
                value = baseUrl,
                onValueChange = { baseUrl = it; markUntested() },
                label = "服务器地址",
                fieldModifier = Modifier.focusRequester(addressFocus),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                TvInputField(
                    value = username,
                    onValueChange = { username = it; markUntested() },
                    label = "用户名",
                    modifier = Modifier.weight(1f),
                )
                TvInputField(
                    value = password,
                    onValueChange = { password = it; markUntested() },
                    label = "密码",
                    modifier = Modifier.weight(1f),
                )
            }
            TvInputField(
                value = rootPath,
                onValueChange = { rootPath = it; markUntested() },
                label = "默认路径",
            )

            Spacer(Modifier.height(6.dp))
            Text(
                "状态：${if (tested) "测试通过" else "未测试"}",
                color = if (tested) MyTvColors.Ok else MyTvColors.TextMuted,
                style = MaterialTheme.typography.bodySmall,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                SecondaryActionButton(
                    text = if (uiState is SettingsUiState.Loading) "连接中…" else "测试连接",
                    onClick = {
                        scope.launch {
                            viewModel.testConnection(baseUrl, username, password, rootPath)
                            tested = viewModel.uiState.value is SettingsUiState.Success
                        }
                    },
                    enabled = uiState !is SettingsUiState.Loading,
                )
                PrimaryActionButton(
                    text = "保存并继续",
                    onClick = {
                        configStore.save(
                            SavedServerConfig(
                                baseUrl = baseUrl.trim().trimEnd('/'),
                                rootPath = rootPath.trim().ifBlank { "/" },
                                username = username,
                                password = password,
                            ),
                        )
                        onDone()
                    },
                    enabled = tested,
                )
            }
        }

        when (val state = uiState) {
            SettingsUiState.Idle -> Unit
            SettingsUiState.Loading -> Text("正在登录并读取 $rootPath …", color = MyTvColors.TextMuted)
            is SettingsUiState.Error -> Text(state.message, color = MyTvColors.Danger)
            is SettingsUiState.Success -> Text("登录成功：${state.files.size} 项", color = MyTvColors.Ok)
        }
        Spacer(Modifier.height(48.dp))
    }

    // 首次进入时滚动到顶部，避免被自动聚焦的输入框顶下去
    LaunchedEffect(Unit) {
        scrollState.scrollTo(0)
        addressFocus.requestFocus()
    }
}
