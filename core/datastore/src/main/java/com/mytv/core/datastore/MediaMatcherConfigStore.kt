package com.mytv.core.datastore

import android.content.Context

/** MediaMatcher 刮削服务配置（AI 识别服务地址）。 */
data class MediaMatcherConfig(
    val url: String = "",
)

class MediaMatcherConfigStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(
        PREFERENCES_NAME,
        Context.MODE_PRIVATE,
    )

    fun load(): MediaMatcherConfig = MediaMatcherConfig(
        url = if (prefs.contains(KEY_URL)) {
            prefs.getString(KEY_URL, "") ?: ""
        } else {
            BuildConfig.DEFAULT_MATCHER_URL.trim().trimEnd('/')
        },
    )

    fun save(config: MediaMatcherConfig) {
        prefs.edit()
            .putString(KEY_URL, config.url.trim().trimEnd('/'))
            .apply()
    }

    companion object {
        private const val PREFERENCES_NAME = "media_matcher_config"
        private const val KEY_URL = "url"
    }
}
