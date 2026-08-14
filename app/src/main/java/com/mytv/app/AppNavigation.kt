package com.mytv.app

import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableStateListOf
import com.mytv.core.model.MediaItem
import com.mytv.core.model.MediaType

/**
 * 轻量导航栈：对应 ui-ia-v1.md §5 的返回栈语义。
 * 带侧栏的页面（Tab/详情）与全屏页面（播放器/向导/手动匹配）统一入栈管理。
 */
sealed interface Screen {
    data object Home : Screen
    data class Library(val mediaType: MediaType) : Screen
    data class MovieDetail(val item: MediaItem) : Screen
    data class ShowDetail(val item: MediaItem) : Screen
    data class Player(val item: MediaItem, val fileName: String? = null, val filePath: String? = null) : Screen
    data object Files : Screen
    data object Settings : Screen
    data object ServerSetup : Screen
    data class TmdbMatch(val fileName: String, val mediaId: String? = null) : Screen
}

@Stable
class AppNavigator(start: Screen = Screen.Home) {
    private val _stack = mutableStateListOf(start)
    val stack: List<Screen> get() = _stack
    val current: Screen get() = _stack.last()

    fun navigate(screen: Screen) {
        _stack.add(screen)
    }

    /** 替换当前页，用于播放器切换下一集，避免返回栈堆叠每一集。 */
    fun replace(screen: Screen) {
        _stack[_stack.lastIndex] = screen
    }

    /** 返回：关闭叠层/详情 → 回上一页 → 根页再按返回则退出（由 Activity 处理）。 */
    fun back(): Boolean {
        if (_stack.size > 1) {
            _stack.removeAt(_stack.lastIndex)
            return true
        }
        return false
    }

    /** 切换主导航 Tab：重置该 Tab 的栈。 */
    fun switchTab(screen: Screen) {
        _stack.clear()
        _stack.add(screen)
    }

    fun resetToHome() {
        _stack.clear()
        _stack.add(Screen.Home)
    }
}

/** 当前页面在侧栏中应高亮的 Tab（对齐线框 .side .item.on）。 */
fun Screen.sidebarTab(): TvDestination? = when (this) {
    Screen.Home -> TvDestination.HOME
    is Screen.Library -> if (mediaType == MediaType.MOVIE) TvDestination.MOVIES else TvDestination.TV_SHOWS
    is Screen.MovieDetail -> TvDestination.MOVIES
    is Screen.ShowDetail -> TvDestination.TV_SHOWS
    Screen.Files -> TvDestination.FILES
    Screen.Settings -> TvDestination.SETTINGS
    is Screen.Player, Screen.ServerSetup, is Screen.TmdbMatch -> null // 全屏页不显示侧栏
}

/** 返回键处理：全屏页/详情先关叠层；根页退出。 */
fun AppNavigator.onBackPressed(onExit: () -> Unit) {
    if (!back()) onExit()
}
