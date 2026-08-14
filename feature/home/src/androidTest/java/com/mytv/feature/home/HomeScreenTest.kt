package com.mytv.feature.home

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.mytv.core.designsystem.MyTvColorScheme
import com.mytv.core.model.MediaItem
import com.mytv.core.model.MediaType
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.MaterialTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * HomeScreen 崩溃回归测试。
 *
 * 回归场景：continueWatching 为空但 recentAdded 非空时，
 * ContinueWatchingRow 内 FocusRequester 未绑定到任何 Composable，
 * LaunchedEffect 仍调用 requestFocus() -> IllegalStateException 闪退。
 */
@RunWith(AndroidJUnit4::class)
@OptIn(ExperimentalTvMaterial3Api::class)
class HomeScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val sampleMovie = MediaItem(
        id = "1",
        title = "测试电影",
        mediaType = MediaType.MOVIE,
    )

    @Test
    fun emptyContinueWatching_nonEmptyRecentAdded_doesNotCrash() {
        // 这就是修复前的崩溃场景
        composeRule.setContent {
            MaterialTheme(colorScheme = MyTvColorScheme) {
                HomeScreen(
                    continueWatching = emptyList(),
                    recentAdded = listOf(sampleMovie),
                    onMediaClick = {},
                    onOpenMovies = {},
                    onOpenShows = {},
                    onOpenFiles = {},
                    onOpenSettings = {},
                )
            }
        }
        // 等待 LaunchedEffect 执行
        composeRule.waitForIdle()
        // 验证最近添加标题出现（说明没崩）
        composeRule.onNodeWithText("最近添加").assertIsDisplayed()
    }

    @Test
    fun bothEmpty_showsEmptyState() {
        composeRule.setContent {
            MaterialTheme(colorScheme = MyTvColorScheme) {
                HomeScreen(
                    continueWatching = emptyList(),
                    recentAdded = emptyList(),
                    onMediaClick = {},
                    onOpenMovies = {},
                    onOpenShows = {},
                    onOpenFiles = {},
                    onOpenSettings = {},
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("还没有媒体").assertIsDisplayed()
    }

    @Test
    fun nonEmptyContinueWatching_rendersTitle() {
        val watching = MediaItem(
            id = "2",
            title = "继续看的剧",
            mediaType = MediaType.TV_SHOW,
            lastPlayPositionMs = 60000,
            durationMs = 120000,
        )
        composeRule.setContent {
            MaterialTheme(colorScheme = MyTvColorScheme) {
                HomeScreen(
                    continueWatching = listOf(watching),
                    recentAdded = listOf(sampleMovie),
                    onMediaClick = {},
                    onOpenMovies = {},
                    onOpenShows = {},
                    onOpenFiles = {},
                    onOpenSettings = {},
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("继续看的剧").assertIsDisplayed()
    }
}
