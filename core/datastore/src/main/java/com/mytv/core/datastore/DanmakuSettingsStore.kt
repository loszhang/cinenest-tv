package com.mytv.core.datastore

import android.content.Context

const val PUBLIC_DANMAKU_URL = "https://api.dandanplay.net"

/** 弹幕显示与行为设置（持久化）。 */
data class DanmakuSettings(
    val enabled: Boolean = true,
    val autoMatch: Boolean = true,
    val fontSize: Int = 36,
    val opacity: Int = 80,
    val offsetSec: Int = 0,
    val density: String = "中",
    val baseUrl: String = PUBLIC_DANMAKU_URL,
)

class DanmakuSettingsStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(
        PREFERENCES_NAME,
        Context.MODE_PRIVATE,
    )

    fun load(): DanmakuSettings = DanmakuSettings(
        enabled = prefs.getBoolean(KEY_ENABLED, true),
        autoMatch = prefs.getBoolean(KEY_AUTO_MATCH, true),
        fontSize = prefs.getInt(KEY_FONT_SIZE, 36),
        opacity = prefs.getInt(KEY_OPACITY, 80),
        offsetSec = prefs.getInt(KEY_OFFSET_SEC, 0),
        density = prefs.getString(KEY_DENSITY, "中") ?: "中",
        baseUrl = if (prefs.contains(KEY_BASE_URL)) {
            prefs.getString(KEY_BASE_URL, PUBLIC_DANMAKU_URL) ?: PUBLIC_DANMAKU_URL
        } else {
            BuildConfig.DEFAULT_DANMAKU_URL.trim().ifBlank { PUBLIC_DANMAKU_URL }
        },
    )

    fun save(settings: DanmakuSettings) {
        prefs.edit()
            .putBoolean(KEY_ENABLED, settings.enabled)
            .putBoolean(KEY_AUTO_MATCH, settings.autoMatch)
            .putInt(KEY_FONT_SIZE, settings.fontSize)
            .putInt(KEY_OPACITY, settings.opacity)
            .putInt(KEY_OFFSET_SEC, settings.offsetSec)
            .putString(KEY_DENSITY, settings.density)
            .putString(KEY_BASE_URL, settings.baseUrl)
            .apply()
    }

    companion object {
        private const val PREFERENCES_NAME = "danmaku_settings"
        private const val KEY_ENABLED = "enabled"
        private const val KEY_AUTO_MATCH = "auto_match"
        private const val KEY_FONT_SIZE = "font_size"
        private const val KEY_OPACITY = "opacity"
        private const val KEY_OFFSET_SEC = "offset_sec"
        private const val KEY_DENSITY = "density"
        private const val KEY_BASE_URL = "base_url"
    }
}
