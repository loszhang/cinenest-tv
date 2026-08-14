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
import com.mytv.core.datastore.SavedServerConfig
import com.mytv.core.datastore.ServerConfigStore
import com.mytv.core.designsystem.MyTvColors
import com.mytv.core.designsystem.PrimaryActionButton
import com.mytv.core.designsystem.SecondaryActionButton
import kotlinx.coroutines.launch

/**
 * 连接向导（ui-wireframes-v1.html #setup，全屏）：
 * 显示名称 / 服务器地址 / 用户名 / 密码 / 默认路径；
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

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MyTvColors.Background)
            .padding(horizontal = 96.dp, vertical = 64.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            "连接 OpenList",
            color = MyTvColors.TextPrimary,
            style = MaterialTheme.typography.headlineMedium,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            if (isFirstRun) {
                "首次使用请先连接 OpenList。填写地址并测试通过后即可进入应用。"
            } else {
                "通过 OpenList 挂载你的网盘。保存并测试成功后即可开始扫描媒体库。"
            },
            color = MyTvColors.TextMuted,
            style = MaterialTheme.typography.bodyMedium,
        )
        Spacer(Modifier.height(28.dp))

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
    }

    LaunchedEffect(Unit) { addressFocus.requestFocus() }
}
