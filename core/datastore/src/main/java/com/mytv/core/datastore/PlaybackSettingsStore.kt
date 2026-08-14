package com.mytv.core.datastore

import android.content.Context

/** 播放行为设置（持久化）。对应 ui-ia-v1.md §4.8 播放子页。 */
data class PlaybackSettings(
    val defaultSubtitle: String = "跟随音频",
    val subtitleEncoding: String = "UTF-8",
    val hardwareDecode: Boolean = true,
    val autoNext: Boolean = true,
    val rememberPosition: Boolean = true,
)

class PlaybackSettingsStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(
        PREFERENCES_NAME,
        Context.MODE_PRIVATE,
    )

    fun load(): PlaybackSettings = PlaybackSettings(
        defaultSubtitle = prefs.getString(KEY_DEFAULT_SUBTITLE, "跟随音频") ?: "跟随音频",
        subtitleEncoding = prefs.getString(KEY_SUBTITLE_ENCODING, "UTF-8") ?: "UTF-8",
        hardwareDecode = prefs.getBoolean(KEY_HARDWARE_DECODE, true),
        autoNext = prefs.getBoolean(KEY_AUTO_NEXT, true),
        rememberPosition = prefs.getBoolean(KEY_REMEMBER_POSITION, true),
    )

    fun save(settings: PlaybackSettings) {
        prefs.edit()
            .putString(KEY_DEFAULT_SUBTITLE, settings.defaultSubtitle)
            .putString(KEY_SUBTITLE_ENCODING, settings.subtitleEncoding)
            .putBoolean(KEY_HARDWARE_DECODE, settings.hardwareDecode)
            .putBoolean(KEY_AUTO_NEXT, settings.autoNext)
            .putBoolean(KEY_REMEMBER_POSITION, settings.rememberPosition)
            .apply()
    }

    companion object {
        private const val PREFERENCES_NAME = "playback_settings"
        private const val KEY_DEFAULT_SUBTITLE = "default_subtitle"
        private const val KEY_SUBTITLE_ENCODING = "subtitle_encoding"
        private const val KEY_HARDWARE_DECODE = "hardware_decode"
        private const val KEY_AUTO_NEXT = "auto_next"
        private const val KEY_REMEMBER_POSITION = "remember_position"
    }
}
