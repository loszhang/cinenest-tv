package com.mytv.core.network

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.BufferedReader
import java.io.EOFException
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.ConnectException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.net.URL

object SimpleHttpClient {

    /**
     * 带网络错误重试 + 硬超时的 GET：
     * - 网络层失败（连接/超时/DNS，code=-1）自动重试 3 次（500ms/1s/1.5s 退避），
     *   应对 WiFi 抖动、DNS 偶发失败（曾导致扫描批量“搜索失败”）；
     * - withTimeout 硬兜底：DNS 阻塞/TCP 黑洞时 Java 层 timeout 可能不生效，
     *   超时即返回错误，避免协程永久挂起（曾导致扫描卡死）。
     * 429 限流不在本层重试（由 TmdbScraper 退避处理）。
     */
    suspend fun get(
        urlString: String,
        headers: Map<String, String> = emptyMap(),
        timeoutMs: Int = DEFAULT_TIMEOUT_MS,
        maxAttempts: Int = DEFAULT_MAX_ATTEMPTS,
    ): Pair<Int, String> = retryableRequest("GET", urlString, headers, timeoutMs, maxAttempts = maxAttempts)

    suspend fun postJson(
        urlString: String,
        jsonBody: String,
        headers: Map<String, String> = emptyMap(),
        timeoutMs: Int = DEFAULT_TIMEOUT_MS,
        maxAttempts: Int = DEFAULT_MAX_ATTEMPTS,
    ): Pair<Int, String> = retryableRequest(
        "POST", urlString, headers, timeoutMs, maxAttempts, jsonBody,
    )

    private suspend fun retryableRequest(
        method: String,
        urlString: String,
        headers: Map<String, String>,
        timeoutMs: Int,
        maxAttempts: Int = DEFAULT_MAX_ATTEMPTS,
        jsonBody: String? = null,
    ): Pair<Int, String> {
        var last = Pair(-1, "网络请求失败")
        val attempts = maxAttempts.coerceIn(1, MAX_ATTEMPTS)
        for (attempt in 1..attempts) {
            last = try {
                withTimeout(timeoutMs + 5_000L) {
                    withContext(Dispatchers.IO) {
                        try {
                            if (method == "POST") {
                                postOnce(urlString, jsonBody!!, headers, timeoutMs)
                            } else {
                                getOnce(urlString, headers, timeoutMs)
                            }
                        } catch (e: Exception) {
                            AppLog.e("SimpleHttpClient", "$method ${LogRedaction.redactUrl(urlString)} failed", e)
                            Pair(-1, networkErrorMessage(e))
                        }
                    }
                }
            } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
                AppLog.e("SimpleHttpClient", "$method timeout: ${LogRedaction.redactUrl(urlString)}")
                Pair(-1, "请求超时")
            }
            // 网络错误（-1）且未达重试上限：退避重试；HTTP 状态码（含 429）直接返回
            if (last.first != -1 || attempt == 3) return last
            delay(500L * attempt)
        }
        return last
    }

    private suspend fun getOnce(
        urlString: String,
        headers: Map<String, String>,
        timeoutMs: Int,
    ): Pair<Int, String> {
        val url = URL(urlString)
        val conn = url.openConnection() as HttpURLConnection
        conn.requestMethod = "GET"
        headers.forEach { (k, v) -> conn.setRequestProperty(k, v) }
        conn.connectTimeout = timeoutMs
        conn.readTimeout = timeoutMs

        val code = conn.responseCode
        val stream = if (code in 200..299) conn.inputStream else conn.errorStream
        val response = BufferedReader(InputStreamReader(stream, "UTF-8")).use { it.readText() }
        return Pair(code, response)
    }

    private suspend fun postOnce(
        urlString: String,
        jsonBody: String,
        headers: Map<String, String>,
        timeoutMs: Int,
    ): Pair<Int, String> {
        val url = URL(urlString)
        val conn = url.openConnection() as HttpURLConnection
        conn.requestMethod = "POST"
        conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8")
        headers.forEach { (k, v) -> conn.setRequestProperty(k, v) }
        conn.doOutput = true
        conn.connectTimeout = timeoutMs
        conn.readTimeout = timeoutMs

        OutputStreamWriter(conn.outputStream, "UTF-8").use { writer ->
            writer.write(jsonBody)
            writer.flush()
        }

        val code = conn.responseCode
        val stream = if (code in 200..299) conn.inputStream else conn.errorStream
        val response = BufferedReader(InputStreamReader(stream, "UTF-8")).use { it.readText() }
        return Pair(code, response)
    }

    private fun networkErrorMessage(error: Exception): String = when (error) {
        is UnknownHostException -> "无法解析服务器地址"
        is ConnectException -> "无法连接服务器"
        is SocketTimeoutException -> "连接服务器超时"
        is EOFException -> "服务器已断开连接"
        else -> when {
            error.cause is EOFException -> "服务器已断开连接"
            else -> "网络请求失败"
        }
    }

    private const val DEFAULT_TIMEOUT_MS = 10_000
    private const val DEFAULT_MAX_ATTEMPTS = 3
    private const val MAX_ATTEMPTS = 3
}
