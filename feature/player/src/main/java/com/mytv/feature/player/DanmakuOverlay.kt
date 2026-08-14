package com.mytv.feature.player

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.sp
import com.mytv.core.model.DanmakuItem

/** 弹幕显示配置（从 DanmakuSettings 映射）。 */
data class DanmakuDisplayConfig(
    val enabled: Boolean = true,
    val fontSize: Int = 36,
    val opacity: Int = 80,
    val offsetSec: Int = 0,
    val density: String = "中",
)

private const val DURATION_MS = 8000f
private const val TOP_PADDING_DP = 16

private data class ActiveDanmaku(
    val item: DanmakuItem,
    val lane: Int,
    val enterAnimMs: Float,
)

/**
 * 弹幕渲染层（Phase 2）：
 * - Canvas + TextMeasurer 绘制，性能优于多 Text 组合
 * - withFrameNanos 驱动平滑滚动
 * - 与 ExoPlayer 位置同步：按 timeMs 触发，seek 后退清空
 * - 支持字号 / 透明度 / 偏移 / 密度（限制同屏轨道数）
 */
@Composable
fun DanmakuOverlay(
    items: List<DanmakuItem>,
    currentPositionMs: Long,
    isPlaying: Boolean,
    config: DanmakuDisplayConfig,
    modifier: Modifier = Modifier,
) {
    if (!config.enabled || items.isEmpty()) return

    val density = LocalDensity.current
    val textMeasurer = rememberTextMeasurer()

    val activeList = remember { mutableStateListOf<ActiveDanmaku>() }
    var lastTriggeredSec by remember { mutableLongStateOf(-1L) }

    var animTimeMs by remember { mutableFloatStateOf(0f) }
    var lastFrameNanos by remember { mutableLongStateOf(0L) }

    val maxLanes = when (config.density) {
        "低" -> 4
        "高" -> 14
        else -> 8
    }

    // 动画时钟：仅在 isPlaying 时累积，暂停时冻结
    LaunchedEffect(isPlaying) {
        if (isPlaying) {
            while (isPlaying) {
                withFrameNanos { nanoTime ->
                    if (lastFrameNanos == 0L) {
                        lastFrameNanos = nanoTime
                    } else {
                        animTimeMs += (nanoTime - lastFrameNanos) / 1_000_000f
                        lastFrameNanos = nanoTime
                    }
                }
            }
        }
        lastFrameNanos = 0L
    }

    // 触发新弹幕 & seek 检测
    LaunchedEffect(currentPositionMs, isPlaying) {
        val adjustedPos = currentPositionMs + config.offsetSec * 1000L
        val sec = adjustedPos / 1000

        if (sec < lastTriggeredSec - 2) {
            activeList.clear()
        }

        if (isPlaying && sec != lastTriggeredSec && sec >= 0) {
            lastTriggeredSec = sec
            val newOnes = items.filter { it.timeMs / 1000 == sec }
            newOnes.forEachIndexed { index, item ->
                val lane = index % maxLanes
                if (activeList.count { it.lane == lane } < 1) {
                    activeList.add(ActiveDanmaku(item, lane, animTimeMs))
                }
            }
        }
    }

    // 清理过期弹幕
    LaunchedEffect(animTimeMs) {
        activeList.removeAll { animTimeMs - it.enterAnimMs > DURATION_MS }
    }

    // items 变化时清空活跃列表
    LaunchedEffect(items) {
        activeList.clear()
        lastTriggeredSec = -1L
    }

    val alpha = (config.opacity / 100f).coerceIn(0f, 1f)
    val fontSizeSp = config.fontSize.sp
    val laneHeightPx = (config.fontSize + 6) * density.density
    val topPaddingPx = TOP_PADDING_DP * density.density

    Canvas(modifier.fillMaxSize()) {
        activeList.forEach { active ->
            val elapsed = animTimeMs - active.enterAnimMs
            if (elapsed < 0f || elapsed > DURATION_MS) return@forEach

            val progress = elapsed / DURATION_MS
            val textStyle = TextStyle(
                color = Color(active.item.colorArgb).copy(alpha = alpha),
                fontSize = fontSizeSp,
                shadow = Shadow(
                    color = Color.Black.copy(alpha = 0.85f),
                    offset = Offset(1f, 1f),
                    blurRadius = 3f,
                ),
            )
            val textLayout = textMeasurer.measure(
                text = AnnotatedString(active.item.text),
                style = textStyle,
            )
            val textWidth = textLayout.size.width
            val x = size.width - progress * (size.width + textWidth)
            val y = active.lane * laneHeightPx + topPaddingPx
            drawText(
                textLayoutResult = textLayout,
                topLeft = Offset(x, y),
            )
        }
    }
}
