@file:OptIn(ExperimentalTvMaterial3Api::class)

package com.mytv.core.designsystem

import androidx.compose.ui.graphics.Color
import androidx.tv.material3.ColorScheme
import androidx.tv.material3.ExperimentalTvMaterial3Api

/**
 * MyTV v1 色板 —— 与 docs/ui-wireframes-v1.html 的 CSS :root token 一一对应。
 * 背景 / 表面 / 焦点 / 按钮 / 状态色全部来源于线框稿，勿随意改动。
 */
object MyTvColors {
    // 页面背景（--bg）
    val Background = Color(0xFF0E0E10)
    // 卡片表面（--surface）
    val Surface = Color(0xFF1A1A1E)
    // 选中/焦点表面（--surface2）
    val Surface2 = Color(0xFF24242A)
    // 侧栏背景（线框 .side 独立背景）
    val Sidebar = Color(0xFF121216)
    // 边框（--border）
    val Border = Color(0xFF33333A)
    // 主文字（--text）
    val TextPrimary = Color(0xFFF2F2F2)
    // 次要文字（--muted）
    val TextMuted = Color(0xFF9A9AA3)
    // 强调色（--accent）
    val Accent = Color(0xFF4C8DFF)
    // 焦点描边（--focus）
    val Focus = Color(0xFFFFFFFF)
    // 危险（--danger）
    val Danger = Color(0xFFFF6B6B)
    // 成功（--ok）
    val Ok = Color(0xFF3DD68C)
    // 海报占位（--poster）
    val Poster = Color(0xFF2A2A30)
    // 浅色主按钮底（.btn.primary background）
    val PrimaryButton = Color(0xFFE8E8ED)
    // 浅色主按钮字（.btn.primary color）
    val OnPrimaryButton = Color(0xFF111111)
    // 播放器渐变三段（.player-bg）
    val PlayerGradStart = Color(0xFF1A2030)
    val PlayerGradMid = Color(0xFF0A0A0C)
    val PlayerGradEnd = Color(0xFF151018)
    // 控制条底色（.controls background #000a）
    val ControlsBg = Color(0x99000000)
    // 控制条边框（#ffffff22）
    val ControlsBorder = Color(0x22FFFFFF)
    // 弹幕抽屉底色（.drawer #121218ee）
    val DrawerBg = Color(0xEE121218)
    // 进度条底（.seek background #444）
    val SeekTrack = Color(0xFF444444)
    // 侧栏当前项底（.side .item.on background = surface2）
    val SidebarActive = Surface2
}

val MyTvColorScheme = ColorScheme(
    primary = MyTvColors.Accent,
    onPrimary = Color.White,
    primaryContainer = MyTvColors.Accent,
    onPrimaryContainer = Color.White,
    inversePrimary = MyTvColors.Accent,
    secondary = MyTvColors.TextMuted,
    onSecondary = Color.Black,
    secondaryContainer = MyTvColors.Surface2,
    onSecondaryContainer = MyTvColors.TextPrimary,
    tertiary = MyTvColors.Ok,
    onTertiary = Color.Black,
    tertiaryContainer = MyTvColors.Surface2,
    onTertiaryContainer = MyTvColors.TextPrimary,
    background = MyTvColors.Background,
    onBackground = MyTvColors.TextPrimary,
    surface = MyTvColors.Surface,
    onSurface = MyTvColors.TextPrimary,
    surfaceVariant = MyTvColors.Surface2,
    onSurfaceVariant = MyTvColors.TextMuted,
    surfaceTint = MyTvColors.Accent,
    inverseSurface = MyTvColors.TextPrimary,
    inverseOnSurface = MyTvColors.Background,
    error = MyTvColors.Danger,
    onError = Color.White,
    errorContainer = MyTvColors.Danger,
    onErrorContainer = Color.White,
    border = MyTvColors.Border,
    borderVariant = MyTvColors.Border,
    scrim = Color.Black,
)
