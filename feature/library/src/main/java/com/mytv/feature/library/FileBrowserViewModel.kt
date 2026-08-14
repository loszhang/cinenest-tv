package com.mytv.feature.library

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

sealed interface FileBrowserUiState {
    data object Idle : FileBrowserUiState
    data object Loading : FileBrowserUiState
    data class Content(
        val path: String,
        val entries: List<FileNode>,
    ) : FileBrowserUiState
    data class Error(
        val path: String,
        val message: String,
    ) : FileBrowserUiState
}

class FileBrowserViewModel(
    private val cloudStorage: CloudStorage = OpenListStorage(),
) {
    private val _uiState = MutableStateFlow<FileBrowserUiState>(FileBrowserUiState.Idle)
    val uiState: StateFlow<FileBrowserUiState> = _uiState.asStateFlow()

    private var config: StorageConfig? = null
    private var rootPath: String = "/"

    suspend fun open(config: StorageConfig, rootPath: String) {
        this.config = config
        this.rootPath = normalizePath(rootPath)
        val loginResult = withContext(Dispatchers.IO) {
            cloudStorage.login(config)
        }
        when (loginResult) {
            is Result.Error -> {
                _uiState.value = FileBrowserUiState.Error(
                    path = this.rootPath,
                    message = "登录失败（${loginResult.code}）：${loginResult.message}",
                )
            }
            is Result.Success -> load(this.rootPath)
        }
    }

    suspend fun load(path: String = currentPath()) {
        val normalizedPath = normalizePath(path)
        _uiState.value = FileBrowserUiState.Loading
        val result = try {
            withContext(Dispatchers.IO) {
                cloudStorage.listFiles(normalizedPath)
            }
        } catch (error: Exception) {
            Result.Error(-1, error.message ?: "读取目录失败", error)
        }
        _uiState.value = when (result) {
            is Result.Success -> FileBrowserUiState.Content(normalizedPath, sortEntries(result.data))
            is Result.Error -> FileBrowserUiState.Error(
                path = normalizedPath,
                message = "读取目录失败（${result.code}）：${result.message}",
            )
        }
    }

    suspend fun enterDirectory(path: String) {
        if (config == null) return
        load(path)
    }

    suspend fun goUp() {
        val path = currentPath()
        if (path == rootPath) return
        val parent = path.substringBeforeLast('/', missingDelimiterValue = "")
            .ifBlank { "/" }
        load(parent)
    }

    fun canGoUp(): Boolean = currentPath() != rootPath

    fun currentPath(): String = when (val state = _uiState.value) {
        is FileBrowserUiState.Content -> state.path
        is FileBrowserUiState.Error -> state.path
        else -> rootPath
    }

    private fun sortEntries(entries: List<FileNode>): List<FileNode> = entries.sortedWith(
        compareBy<FileNode> { !it.isDirectory }.thenBy(String.CASE_INSENSITIVE_ORDER) { it.name },
    )

    private fun normalizePath(path: String): String {
        val trimmed = path.trim()
        if (trimmed.isBlank() || trimmed == "/") return "/"
        return "/${trimmed.trim('/') }"
    }
}
