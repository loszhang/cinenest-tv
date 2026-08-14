@file:OptIn(ExperimentalTvMaterial3Api::class)

package com.mytv.core.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import coil.compose.SubcomposeAsyncImage

/**
 * 海报图片组件（Phase 1）：
 * - url 非空 -> Coil SubcomposeAsyncImage 加载 TMDB 真图
 * - 加载中 -> Poster 色块（Box 底色已覆盖）
 * - 失败 / url 空 -> Poster 色块 + 首字回退
 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun AsyncPoster(
    url: String?,
    fallbackText: String,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(4.dp),
) {
    Box(
        modifier = modifier
            .background(MyTvColors.Poster, shape),
        contentAlignment = Alignment.Center,
    ) {
        if (url.isNullOrBlank()) {
            FallbackLetter(fallbackText)
        } else {
            SubcomposeAsyncImage(
                model = url,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                loading = { /* Box 底色 Poster 已作为占位 */ },
                error = { FallbackLetter(fallbackText) },
            )
        }
    }
}

/** Poster 色块 + 首字回退。 */
@Composable
private fun FallbackLetter(text: String) {
    Text(
        text = text.take(1),
        color = MyTvColors.TextMuted,
        style = MaterialTheme.typography.headlineSmall,
    )
}
