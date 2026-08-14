package com.mytv.feature.player

import com.mytv.core.model.CloudStorage
import com.mytv.core.model.Result
import com.mytv.core.model.StorageConfig
import com.mytv.storage.openlist.OpenListStorage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

/** 播放地址解析状态。 */
sealed interface PlayerUiState {
    data object Idle : PlayerUiState
    data object Resolving : PlayerUiState
    data class Ready(val url: String) : PlayerUiState
    data class Error(val message: String) : PlayerUiState
}

/**
 * 解析 OpenList 文件路径 -> 可播放 URL。
 * Phase 0：登录 -> getPlayUrl -> 返回直链供 ExoPlayer 播放。
 */
class PlayerViewModel(
    private val cloudStorage: CloudStorage = OpenListStorage(),
) {
    private val _uiState = MutableStateFlow<PlayerUiState>(PlayerUiState.Idle)
    val uiState: StateFlow<PlayerUiState> = _uiState.asStateFlow()

    /**
     * 解析真实播放地址。
     * @param config 已保存的服务器配置
     * @param filePath OpenList 逻辑路径（如 /115/电影/xxx.mkv）
     */
    suspend fun resolvePlayUrl(config: StorageConfig, filePath: String) {
        _uiState.value = PlayerUiState.Resolving

        val loginResult = try {
            withContext(Dispatchers.IO) { cloudStorage.login(config) }
        } catch (e: Exception) {
            Result.Error(-1, e.message ?: "网络连接失败", e)
        }

        when (loginResult) {
            is Result.Error -> _uiState.value = PlayerUiState.Error(
                "登录失败（${loginResult.code}）：${loginResult.message}",
            )
            is Result.Success -> {
                val urlResult = try {
                    withContext(Dispatchers.IO) { cloudStorage.getPlayUrl(filePath) }
                } catch (e: Exception) {
                    Result.Error(-1, e.message ?: "网络连接失败", e)
                }
                when (urlResult) {
                    is Result.Success -> _uiState.value = PlayerUiState.Ready(urlResult.data)
                    is Result.Error -> _uiState.value = PlayerUiState.Error(
                        "获取播放地址失败（${urlResult.code}）：${urlResult.message}",
                    )
                }
            }
        }
    }

    fun reset() {
        _uiState.value = PlayerUiState.Idle
    }
}
