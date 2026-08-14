package com.mytv.storage.openlist

import com.mytv.core.model.DEFAULT_PLAYBACK_UA
import com.mytv.core.model.*
import com.mytv.core.network.SimpleHttpClient
import org.json.JSONObject

class OpenListStorage : CloudStorage {
    private var baseUrl = ""
    private var authToken = ""

    override suspend fun login(config: StorageConfig): Result<String> {
        baseUrl = config.baseUrl.trimEnd('/')
        val url = "$baseUrl/api/auth/login"
        val payload = JSONObject().apply {
            put("username", config.username)
            put("password", config.password)
        }.toString()

        val headers = mapOf("User-Agent" to DEFAULT_PLAYBACK_UA)
        val (code, responseJson) = SimpleHttpClient.postJson(url, payload, headers)
        if (code !in 200..299 || responseJson.isBlank()) {
            return requestError("登录", code, responseJson)
        }

        try {
            val root = JSONObject(responseJson)
            val resCode = root.optInt("code", -1)
            if (resCode == 200) {
                val data = root.optJSONObject("data")
                authToken = data?.optString("token", "") ?: ""
                return Result.Success(authToken)
            } else {
                val msg = root.optString("message", "Unknown error")
                return Result.Error(resCode, msg)
            }
        } catch (e: Exception) {
            return Result.Error(-1, "Parse error: ${e.message}", e)
        }
    }

    override suspend fun listFiles(path: String): Result<List<FileNode>> {
        if (baseUrl.isBlank()) return Result.Error(-1, "Not logged in")
        val url = "$baseUrl/api/fs/list"
        val payload = JSONObject().apply {
            put("path", path)
            put("page", 1)
            put("per_page", 400)
        }.toString()

        val headers = if (authToken.isNotBlank()) {
            mapOf("Authorization" to authToken, "User-Agent" to DEFAULT_PLAYBACK_UA)
        } else {
            mapOf("User-Agent" to DEFAULT_PLAYBACK_UA)
        }
        val (code, responseJson) = SimpleHttpClient.postJson(url, payload, headers)
        if (code !in 200..299 || responseJson.isBlank()) {
            return requestError("读取文件列表", code, responseJson)
        }

        try {
            val root = JSONObject(responseJson)
            val resCode = root.optInt("code", -1)
            if (resCode == 200) {
                val data = root.optJSONObject("data")
                val content = data?.optJSONArray("content")
                val nodes = mutableListOf<FileNode>()
                if (content != null) {
                    for (i in 0 until content.length()) {
                        val item = content.getJSONObject(i)
                        val name = item.optString("name", "")
                        val isDir = item.optBoolean("is_dir", false)
                        val size = item.optLong("size", 0L)
                        val updatedAt = item.optLong("modified", 0L)
                        val fullPath = if (path == "/") "/$name" else "${path.trimEnd('/')}/$name"
                        val type = if (isDir) {
                            FileType.FOLDER
                        } else if (name.matches(Regex(".*\\.(mkv|mp4|avi|mov|webm|m4v|ts|m2ts)$", RegexOption.IGNORE_CASE))) {
                            FileType.VIDEO
                        } else {
                            FileType.OTHER
                        }

                        nodes.add(FileNode(fullPath, name, fullPath, size, isDir, type, updatedAt))
                    }
                }
                return Result.Success(nodes)
            } else {
                val msg = root.optString("message", "Unknown error")
                return Result.Error(resCode, msg)
            }
        } catch (e: Exception) {
            return Result.Error(-1, "Parse error: ${e.message}", e)
        }
    }

    override suspend fun getPlayUrl(path: String): Result<String> {
        if (baseUrl.isBlank()) return Result.Error(-1, "Not logged in")
        val url = "$baseUrl/api/fs/get"
        val payload = JSONObject().apply {
            put("path", path)
        }.toString()

        val headers = if (authToken.isNotBlank()) {
            mapOf("Authorization" to authToken, "User-Agent" to DEFAULT_PLAYBACK_UA)
        } else {
            mapOf("User-Agent" to DEFAULT_PLAYBACK_UA)
        }
        val (code, responseJson) = SimpleHttpClient.postJson(url, payload, headers)
        if (code !in 200..299 || responseJson.isBlank()) {
            return requestError("获取播放地址", code, responseJson)
        }

        try {
            val root = JSONObject(responseJson)
            val resCode = root.optInt("code", -1)
            if (resCode == 200) {
                val data = root.optJSONObject("data")
                val rawUrl = data?.optString("raw_url", "") ?: ""
                if (rawUrl.isNotBlank()) {
                    return Result.Success(rawUrl)
                } else {
                    return Result.Error(-1, "raw url not found")
                }
            } else {
                val msg = root.optString("message", "Unknown error")
                return Result.Error(resCode, msg)
            }
        } catch (e: Exception) {
            return Result.Error(-1, "Parse error: ${e.message}", e)
        }
    }

    private fun requestError(operation: String, code: Int, detail: String): Result.Error {
        val message = if (code == -1) {
            "${operation}失败：${detail.ifBlank { "网络请求失败" }}。请确认 OpenList 服务已启动且服务器地址可访问"
        } else {
            "${operation}失败（HTTP $code）"
        }
        return Result.Error(code, message)
    }
}
