package com.mytv.feature.home

import com.mytv.core.model.MediaItem
import com.mytv.core.model.CloudStorage
import com.mytv.core.model.FileNode
import com.mytv.core.model.Result
import com.mytv.storage.openlist.OpenListStorage

sealed class HomeUiState {
    object Loading : HomeUiState()
    data class Success(val continueWatchList: List<MediaItem>, val recentAdded: List<FileNode>) : HomeUiState()
    data class Error(val message: String) : HomeUiState()
}

class HomeViewModel(
    private val cloudStorage: CloudStorage = OpenListStorage()
) {
    suspend fun loadHomeData(rootPath: String = "/"): HomeUiState {
        return when (val result = cloudStorage.listFiles(rootPath)) {
            is Result.Success -> {
                HomeUiState.Success(
                    continueWatchList = emptyList(),
                    recentAdded = result.data
                )
            }
            is Result.Error -> {
                HomeUiState.Error(result.message)
            }
        }
    }
}
