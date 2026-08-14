@file:OptIn(ExperimentalTvMaterial3Api::class)

package com.mytv.core.designsystem

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.zIndex
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text

/**
 * 与 ui-wireframes-v1.html 一一对应的通用控件。
 * 焦点表现统一为「单层强调色描边 + 轻微放大」，让当前遥控器焦点清晰但不遮挡内容。
 */

/** 侧栏导航项：当前焦点使用描边；当前页面仅用文字颜色提示。 */
@Composable
fun SidebarNavItem(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var focused by remember { mutableStateOf(false) }
    val focusRequester = remember { FocusRequester() }
    val scale by animateFloatAsState(if (focused) 1.01f else 1f, label = "sidebarScale")
    Box(
        modifier = modifier
            .fillMaxWidth()
            .focusRequester(focusRequester)
            .onFocusChanged { focused = it.isFocused }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {
                    focusRequester.requestFocus()
                    onClick()
                },
            )
            .scale(scale)
            .background(if (focused) MyTvColors.Surface2 else Color.Transparent, RoundedCornerShape(8.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(
            text = label,
            color = when {
                focused -> Color.White
                selected -> MyTvColors.Accent
                else -> MyTvColors.TextMuted
            },
            maxLines = 1,
        )
        FocusOverlay(focused, RoundedCornerShape(8.dp))
    }
}

/** 主操作按钮：焦点由单一 focused 状态表示，鼠标点击会先请求焦点。 */
@Composable
fun PrimaryActionButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    var focused by remember { mutableStateOf(false) }
    val focusRequester = remember { FocusRequester() }
    val scale by animateFloatAsState(if (focused) 1.02f else 1f, label = "primaryBtnScale")
    val bg = if (enabled) MyTvColors.PrimaryButton else MyTvColors.Surface2
    val fg = if (enabled) MyTvColors.OnPrimaryButton else MyTvColors.TextMuted
    Box(
        modifier = modifier
            .focusRequester(focusRequester)
            .onFocusChanged { focused = it.isFocused }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                enabled = enabled,
                onClick = {
                    focusRequester.requestFocus()
                    onClick()
                },
            )
            .scale(scale)
            .background(bg, RoundedCornerShape(6.dp))
            .padding(horizontal = 14.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = fg)
        FocusOverlay(focused, RoundedCornerShape(6.dp))
    }
}

/** 次要操作按钮：焦点由单一 focused 状态表示。 */
@Composable
fun SecondaryActionButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    borderColor: Color = MyTvColors.Border,
    textColor: Color = MyTvColors.TextPrimary,
) {
    var focused by remember { mutableStateOf(false) }
    val focusRequester = remember { FocusRequester() }
    val scale by animateFloatAsState(if (focused) 1.02f else 1f, label = "secondaryBtnScale")
    Box(
        modifier = modifier
            .focusRequester(focusRequester)
            .onFocusChanged { focused = it.isFocused }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                enabled = enabled,
                onClick = {
                    focusRequester.requestFocus()
                    onClick()
                },
            )
            .scale(scale)
            .background(MyTvColors.Surface2, RoundedCornerShape(6.dp))
            .padding(horizontal = 14.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = if (enabled) textColor else MyTvColors.TextMuted)
        FocusOverlay(focused && enabled, RoundedCornerShape(6.dp))
    }
}

/** 通用可聚焦容器：焦点由单一 focused 状态表示。 */
@Composable
fun FocusableCard(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    shape: RoundedCornerShape = RoundedCornerShape(4.dp),
    focusScale: Float = 1.02f,
    content: @Composable BoxScope.() -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val focusRequester = remember { FocusRequester() }
    val scale by animateFloatAsState(if (focused) focusScale else 1f, label = "cardScale")
    Box(
        modifier = modifier
            .focusRequester(focusRequester)
            .onFocusChanged { focused = it.isFocused }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {
                    focusRequester.requestFocus()
                    onClick()
                },
            )
            .scale(scale),
    ) {
        content()
        FocusOverlay(focused, shape)
    }
}

/** 列表行：焦点由单一 focused 状态表示。 */
@Composable
fun FocusableListRow(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val focusRequester = remember { FocusRequester() }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .focusRequester(focusRequester)
            .onFocusChanged { focused = it.isFocused }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                enabled = enabled,
                onClick = {
                    focusRequester.requestFocus()
                    onClick()
                },
            )
            .background(if (focused) MyTvColors.Surface2 else Color.Transparent, RoundedCornerShape(6.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            content = content,
        )
        FocusOverlay(focused && enabled, RoundedCornerShape(6.dp))
    }
}

/** 胶囊 chip：selected 是业务状态，焦点框只由 focused 控制。 */
@Composable
fun Chip(
    text: String,
    selected: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var focused by remember { mutableStateOf(false) }
    val focusRequester = remember { FocusRequester() }
    Box(
        modifier = modifier
            .focusRequester(focusRequester)
            .onFocusChanged { focused = it.isFocused }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {
                    focusRequester.requestFocus()
                    onClick()
                },
            )
            .background(if (selected) MyTvColors.Surface2 else Color.Transparent, RoundedCornerShape(999.dp))
            .padding(horizontal = 14.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = if (focused || selected) Color.White else MyTvColors.TextMuted)
        FocusOverlay(focused, RoundedCornerShape(999.dp))
    }
}

/** 焦点框放在控件内容之后，确保海报、图片和背景不会覆盖它。 */
@Composable
private fun BoxScope.FocusOverlay(
    focused: Boolean,
    shape: RoundedCornerShape,
) {
    if (!focused) return
    Box(
        modifier = Modifier
            .matchParentSize()
            .zIndex(1f)
            .border(2.dp, MyTvColors.Accent, shape),
    )
}


/** 页面标题行：标题 + 右侧次要信息（线框 .main h2 + muted float:right）。 */
@Composable
fun HeaderRow(
    title: String,
    modifier: Modifier = Modifier,
    trailing: @Composable (() -> Unit)? = null,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            title,
            style = MaterialTheme.typography.headlineSmall,
            color = MyTvColors.TextPrimary,
            modifier = Modifier.weight(1f, fill = false),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Box(modifier = Modifier.weight(1f))
        trailing?.invoke()
    }
}

/** 行标签（.row-label）。 */
@Composable
fun RowLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        color = MyTvColors.TextMuted,
        style = MaterialTheme.typography.labelMedium,
        modifier = modifier,
    )
}

/** 1.5dp 描边矢量图标（.ficon，v1 规范禁用 emoji）。 */
object AppIcons {
    private fun strokeIcon(name: String, pathData: String): ImageVector =
        ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            addPath(
                pathData = PathParser().parsePathString(pathData).toNodes(),
                fill = null,
                stroke = SolidColor(Color.Black), // 用 tint 着色
                strokeLineWidth = 1.5f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
        }.build()

    /** 文件夹：M3 6a1 1 0 0 1 1-1h5l2 2h9a1 1 0 0 1 1 1v9a1 1 0 0 1-1 1H4a1 1 0 0 1-1-1z */
    val Folder: ImageVector by lazy {
        strokeIcon(
            "Folder",
            "M3 6a1 1 0 0 1 1-1h5l2 2h9a1 1 0 0 1 1 1v9a1 1 0 0 1-1 1H4a1 1 0 0 1-1-1z",
        )
    }

    /** 视频：圆角矩形 + 播放三角。 */
    val Video: ImageVector by lazy {
        strokeIcon(
            "Video",
            "M3 7a2 2 0 0 1 2-2h14a2 2 0 0 1 2 2v10a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2z M10 9l5 3-5 3z",
        )
    }

    /** 播放三角（详情页 ▶）。 */
    val Play: ImageVector by lazy {
        strokeIcon("Play", "M8 5v14l11-7z")
    }

    /** 返回箭头。 */
    val Back: ImageVector by lazy {
        strokeIcon("Back", "M19 12H5 M12 19l-7-7 7-7")
    }

    /** 搜索。 */
    val Search: ImageVector by lazy {
        strokeIcon("Search", "M21 21l-4.35-4.35 M11 19a8 8 0 1 0 0-16 8 8 0 0 0 0 16z")
    }
}

/** 图标+文字 行内元素（文件行用）。 */
@Composable
fun IconLabel(
    icon: ImageVector,
    label: String,
    modifier: Modifier = Modifier,
    tint: Color = MyTvColors.TextMuted,
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Image(
            imageVector = icon,
            contentDescription = null,
            colorFilter = ColorFilter.tint(tint),
            modifier = Modifier.size(18.dp),
        )
        Text(
            text = label,
            color = MyTvColors.TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
