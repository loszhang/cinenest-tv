package com.mytv.feature.settings

import com.mytv.core.model.CloudStorage
import com.mytv.core.model.FileNode
import com.mytv.core.model.Result
import com.mytv.core.model.StorageConfig
import com.mytv.storage.openlist.OpenListStorage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

sealed interface SettingsUiState {
    data object Idle : SettingsUiState
    data object Loading : SettingsUiState
    data class Success(
        val rootPath: String,
        val files: List<FileNode>,
    ) : SettingsUiState
    data class Error(val message: String) : SettingsUiState
}

class SettingsViewModel(
    private val cloudStorage: CloudStorage = OpenListStorage(),
) {
    private val _uiState = MutableStateFlow<SettingsUiState>(SettingsUiState.Idle)
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    suspend fun testConnection(
        baseUrl: String,
        username: String,
        password: String,
        rootPath: String,
    ) {
        val normalizedBaseUrl = baseUrl.trim().trimEnd('/')
        val normalizedRootPath = rootPath.trim().ifBlank { "/" }

        if (normalizedBaseUrl.isBlank()) {
            _uiState.value = SettingsUiState.Error("请输入 OpenList 地址")
            return
        }
        if (!normalizedBaseUrl.startsWith("http://") && !normalizedBaseUrl.startsWith("https://")) {
            _uiState.value = SettingsUiState.Error("地址必须以 http:// 或 https:// 开头")
            return
        }
        if (username.isBlank() || password.isBlank()) {
            _uiState.value = SettingsUiState.Error("请输入用户名和密码")
            return
        }

        _uiState.value = SettingsUiState.Loading
        val loginResult: Result<String> = try {
            withContext(Dispatchers.IO) {
                cloudStorage.login(
                    StorageConfig(
                        baseUrl = normalizedBaseUrl,
                        username = username,
                        password = password,
                    ),
                )
            }
        } catch (error: Exception) {
            Result.Error(-1, error.message ?: "网络连接失败", error)
        }

        when (loginResult) {
            is Result.Error -> _uiState.value = SettingsUiState.Error(
                "登录失败（${loginResult.code}）：${loginResult.message}",
            )

            is Result.Success -> {
                val listResult: Result<List<FileNode>> = try {
                    withContext(Dispatchers.IO) {
                        cloudStorage.listFiles(normalizedRootPath)
                    }
                } catch (error: Exception) {
                    Result.Error(-1, error.message ?: "网络连接失败", error)
                }
                when (listResult) {
                    is Result.Success -> _uiState.value = SettingsUiState.Success(
                        rootPath = normalizedRootPath,
                        files = listResult.data,
                    )

                    is Result.Error -> _uiState.value = SettingsUiState.Error(
                        "登录成功，但读取目录失败（${listResult.code}）：${listResult.message}",
                    )
                }
            }
        }
    }

    fun reset() {
        _uiState.value = SettingsUiState.Idle
    }
}
