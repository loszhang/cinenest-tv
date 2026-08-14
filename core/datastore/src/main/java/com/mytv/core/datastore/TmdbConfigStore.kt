package com.mytv.core.datastore

import android.content.Context

/** TMDB 配置（API Key / 语言）。 */
data class TmdbConfig(
    val apiKey: String = "",
    val language: String = "zh-CN",
)

class TmdbConfigStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(
        PREFERENCES_NAME,
        Context.MODE_PRIVATE,
    )

    fun load(): TmdbConfig = TmdbConfig(
        apiKey = if (prefs.contains(KEY_API_KEY)) {
            prefs.getString(KEY_API_KEY, "") ?: ""
        } else {
            BuildConfig.DEFAULT_TMDB_API_KEY
        },
        language = prefs.getString(KEY_LANGUAGE, "zh-CN") ?: "zh-CN",
    )

    fun save(config: TmdbConfig) {
        prefs.edit()
            .putString(KEY_API_KEY, config.apiKey)
            .putString(KEY_LANGUAGE, config.language)
            .apply()
    }

    companion object {
        private const val PREFERENCES_NAME = "tmdb_config"
        private const val KEY_API_KEY = "api_key"
        private const val KEY_LANGUAGE = "language"
    }
}
