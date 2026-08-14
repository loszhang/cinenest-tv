package com.mytv.core.datastore

import android.content.Context

data class SavedServerConfig(
    val baseUrl: String,
    val rootPath: String,
    val username: String,
    val password: String,
)

class ServerConfigStore(context: Context) {
    private val preferences = context.applicationContext.getSharedPreferences(
        PREFERENCES_NAME,
        Context.MODE_PRIVATE,
    )

    fun load(): SavedServerConfig? {
        if (!preferences.contains(KEY_BASE_URL)) return bundledDefaultOrNull()

        val rawPassword = preferences.getString(KEY_PASSWORD, "") ?: ""
        val password = PasswordEncryption.decrypt(rawPassword)
        val config = SavedServerConfig(
            baseUrl = preferences.getString(KEY_BASE_URL, "") ?: "",
            rootPath = preferences.getString(KEY_ROOT_PATH, "/") ?: "/",
            username = preferences.getString(KEY_USERNAME, "") ?: "",
            password = password,
        )
        if (password.isNotEmpty() && PasswordEncryption.needsReencrypt(rawPassword)) {
            save(config)
        }
        return config
    }

    fun save(config: SavedServerConfig) {
        preferences.edit()
            .putString(KEY_BASE_URL, config.baseUrl)
            .putString(KEY_ROOT_PATH, config.rootPath)
            .putString(KEY_USERNAME, config.username)
            .putString(KEY_PASSWORD, PasswordEncryption.encrypt(config.password))
            .apply()
    }

    fun clear() {
        preferences.edit().clear().apply()
    }

    companion object {
        private const val PREFERENCES_NAME = "server_config"
        private const val KEY_BASE_URL = "base_url"
        private const val KEY_ROOT_PATH = "root_path"
        private const val KEY_USERNAME = "username"
        private const val KEY_PASSWORD = "password"

        /** 仅来自未跟踪的 secrets.properties；公开构建为空。 */
        private fun bundledDefaultOrNull(): SavedServerConfig? {
            val baseUrl = BuildConfig.DEFAULT_OPENLIST_URL.trim().trimEnd('/')
            if (baseUrl.isEmpty()) return null
            return SavedServerConfig(
                baseUrl = baseUrl,
                rootPath = BuildConfig.DEFAULT_OPENLIST_ROOT.trim().ifBlank { "/" },
                username = BuildConfig.DEFAULT_OPENLIST_USERNAME,
                password = BuildConfig.DEFAULT_OPENLIST_PASSWORD,
            )
        }
    }
}
