package com.mytv.core.datastore

import android.content.Context
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.security.SecureRandom
import java.util.Collections
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit

/**
 * 局域网配置页。默认关闭，需在 TV 设置中显式开启。
 *
 * 开启后生成短期 PIN；读取/保存配置都必须带上 PIN。
 * 页面不会返回已保存的 OpenList 密码；密码输入框留空表示保留原密码。
 */
object ConfigWebServer {
    const val PORT = 8090
    const val SESSION_TTL_MS = 10 * 60 * 1000L
    private const val MAX_PIN_FAILURES = 5
    private const val LOCKOUT_MS = 60_000L

    private val executor = Executors.newCachedThreadPool()
    private val scheduler = Executors.newSingleThreadScheduledExecutor()
    private val random = SecureRandom()

    @Volatile private var serverSocket: ServerSocket? = null
    @Volatile private var lastError: String? = null
    @Volatile private var session: Session? = null
    @Volatile private var pinFailures = 0
    @Volatile private var lockUntilMs = 0L
    private var stopFuture: ScheduledFuture<*>? = null

    private data class Session(
        val pin: String,
        val csrf: String,
        val expiresAtMs: Long,
    )

    @Synchronized
    fun start(context: Context): String {
        if (isRunning()) {
            return session?.pin.orEmpty()
        }
        val appContext = context.applicationContext
        try {
            val socket = ServerSocket().apply {
                reuseAddress = true
                bind(InetSocketAddress(PORT))
            }
            serverSocket = socket
            lastError = null
            pinFailures = 0
            lockUntilMs = 0L
            session = Session(
                pin = generatePin(),
                csrf = generateToken(),
                expiresAtMs = System.currentTimeMillis() + SESSION_TTL_MS,
            )
            stopFuture?.cancel(false)
            stopFuture = scheduler.schedule({ stop() }, SESSION_TTL_MS, TimeUnit.MILLISECONDS)
            executor.execute {
                while (!socket.isClosed) {
                    try {
                        val client = socket.accept()
                        executor.execute { handleClient(appContext, client) }
                    } catch (_: Exception) {
                        if (!socket.isClosed) lastError = "配置服务连接异常"
                    }
                }
            }
        } catch (e: Exception) {
            lastError = e.message ?: "端口 $PORT 启动失败"
            session = null
        }
        return session?.pin.orEmpty()
    }

    @Synchronized
    fun stop() {
        stopFuture?.cancel(false)
        stopFuture = null
        session = null
        pinFailures = 0
        lockUntilMs = 0L
        try {
            serverSocket?.close()
        } catch (_: Exception) {
        }
        serverSocket = null
    }

    fun isRunning(): Boolean {
        expireIfNeeded()
        return serverSocket?.isClosed == false && session != null
    }

    fun currentPin(): String? = if (isRunning()) session?.pin else null

    fun remainingText(): String {
        val remaining = (session?.expiresAtMs ?: return "已关闭") - System.currentTimeMillis()
        if (remaining <= 0) return "已关闭"
        val minutes = remaining / 60_000
        val seconds = (remaining % 60_000) / 1000
        return "剩余 ${minutes}分${seconds}秒"
    }

    fun statusText(): String {
        expireIfNeeded()
        return lastError?.let { "网页配置服务不可用：$it" }
            ?: if (!isRunning()) {
                "网页配置已关闭"
            } else {
                accessUrls().firstOrNull()?.let { "网页配置：$it" }
                    ?: "网页配置：http://电视IP:$PORT"
            }
    }

    fun accessUrls(): List<String> = try {
        Collections.list(NetworkInterface.getNetworkInterfaces())
            .filter { it.isUp && !it.isLoopback }
            .flatMap { Collections.list(it.inetAddresses) }
            .filterIsInstance<Inet4Address>()
            .filter { !it.isLoopbackAddress && !it.isLinkLocalAddress }
            .map { "http://${it.hostAddress}:$PORT" }
            .distinct()
    } catch (_: Exception) {
        emptyList()
    }

    private fun expireIfNeeded() {
        val current = session ?: return
        if (System.currentTimeMillis() >= current.expiresAtMs) {
            stop()
        }
    }

    private fun generatePin(): String = (100000 + random.nextInt(900000)).toString()

    private fun generateToken(): String {
        val bytes = ByteArray(16)
        random.nextBytes(bytes)
        return bytes.joinToString("") { "%02x".format(it) }
    }

    private fun handleClient(context: Context, socket: java.net.Socket) {
        socket.use { client ->
            client.soTimeout = 5_000
            val input = BufferedInputStream(client.getInputStream())
            val output = BufferedOutputStream(client.getOutputStream())
            try {
                expireIfNeeded()
                val requestLine = readLine(input) ?: return
                val parts = requestLine.split(' ')
                if (parts.size < 2) return
                val method = parts[0].uppercase()
                val target = parts[1]
                val path = target.substringBefore('?')
                val query = target.substringAfter('?', "")
                val headers = LinkedHashMap<String, String>()
                var contentLength = 0
                while (true) {
                    val line = readLine(input) ?: break
                    if (line.isEmpty()) break
                    val name = line.substringBefore(':').trim().lowercase()
                    val value = line.substringAfter(':', "").trim()
                    headers[name] = value
                    if (name == "content-length") {
                        contentLength = value.toIntOrNull() ?: 0
                    }
                }
                val body = if (contentLength > 0) {
                    val bytes = ByteArray(contentLength.coerceAtMost(64 * 1024))
                    var offset = 0
                    while (offset < bytes.size && offset < contentLength) {
                        val count = input.read(bytes, offset, bytes.size - offset)
                        if (count <= 0) break
                        offset += count
                    }
                    String(bytes, 0, offset, StandardCharsets.UTF_8)
                } else ""

                when {
                    method == "GET" && path == "/" ->
                        respond(output, 200, "text/html; charset=utf-8", PAGE_HTML)
                    method == "GET" && path == "/api/config" ->
                        handleRead(context, headers, parseQuery(query), output)
                    method == "POST" && path == "/api/config" ->
                        handleSave(context, headers, body, output)
                    else -> respondJson(output, 404, JSONObject().put("ok", false).put("message", "Not found"))
                }
            } catch (e: Exception) {
                respondJson(output, 500, JSONObject().put("ok", false).put("message", e.message ?: "保存失败"))
            } finally {
                try { output.flush() } catch (_: Exception) {}
            }
        }
    }

    private fun handleRead(
        context: Context,
        headers: Map<String, String>,
        query: Map<String, String>,
        output: BufferedOutputStream,
    ) {
        if (!isAllowedOrigin(headers)) {
            respondJson(output, 403, JSONObject().put("ok", false).put("message", "来源不被允许"))
            return
        }
        val pin = headers["x-pin"].orEmpty().ifBlank { query["pin"].orEmpty() }
        if (!acceptPin(pin)) {
            respondJson(output, 401, JSONObject().put("ok", false).put("message", pinErrorMessage()))
            return
        }
        respondJson(output, 200, loadConfigJson(context).put("csrf", session?.csrf.orEmpty()))
    }

    private fun handleSave(
        context: Context,
        headers: Map<String, String>,
        body: String,
        output: BufferedOutputStream,
    ) {
        if (!isAllowedOrigin(headers)) {
            respondJson(output, 403, JSONObject().put("ok", false).put("message", "来源不被允许"))
            return
        }
        val values = parseForm(body)
        val pin = headers["x-pin"].orEmpty().ifBlank { values["pin"].orEmpty() }
        if (!acceptPin(pin)) {
            respondJson(output, 401, JSONObject().put("ok", false).put("message", pinErrorMessage()))
            return
        }
        val csrf = values["csrf"].orEmpty()
        if (csrf.isBlank() || csrf != session?.csrf) {
            respondJson(output, 403, JSONObject().put("ok", false).put("message", "会话已失效，请重新读取配置"))
            return
        }
        saveConfig(context, values, output)
    }

    private fun acceptPin(pin: String): Boolean {
        val now = System.currentTimeMillis()
        val current = session ?: return false
        if (now >= current.expiresAtMs) {
            stop()
            return false
        }
        if (now < lockUntilMs) return false
        if (pin == current.pin) {
            pinFailures = 0
            return true
        }
        pinFailures += 1
        if (pinFailures >= MAX_PIN_FAILURES) {
            lockUntilMs = now + LOCKOUT_MS
        }
        return false
    }

    private fun pinErrorMessage(): String {
        val now = System.currentTimeMillis()
        return if (now < lockUntilMs) "PIN 错误次数过多，请稍后再试" else "PIN 错误"
    }

    private fun isAllowedOrigin(headers: Map<String, String>): Boolean {
        val host = headers["host"] ?: return false
        val origin = headers["origin"]
        if (!origin.isNullOrBlank()) {
            return origin.equals("http://$host", true) || origin.equals("https://$host", true)
        }
        val referer = headers["referer"]
        if (!referer.isNullOrBlank()) {
            return referer.startsWith("http://$host", true) || referer.startsWith("https://$host", true)
        }
        return true
    }

    private fun loadConfigJson(context: Context): JSONObject {
        val server = ServerConfigStore(context).load()
        val danmaku = DanmakuSettingsStore(context).load()
        val matcher = MediaMatcherConfigStore(context).load()
        return JSONObject()
            .put("ok", true)
            .put("openlistBaseUrl", server?.baseUrl.orEmpty())
            .put("openlistRootPath", server?.rootPath.orEmpty())
            .put("openlistUsername", server?.username.orEmpty())
            .put("openlistHasPassword", !server?.password.isNullOrEmpty())
            .put("danmakuUrl", danmaku.baseUrl)
            .put("matcherUrl", matcher.url)
    }

    private fun saveConfig(context: Context, values: Map<String, String>, output: BufferedOutputStream) {
        val baseUrl = values["openlistBaseUrl"].orEmpty().trim().trimEnd('/')
        val rootPath = values["openlistRootPath"].orEmpty().trim().ifBlank { "/" }
        val username = values["openlistUsername"].orEmpty()
        val newPassword = values["openlistPassword"].orEmpty()
        val danmakuUrl = values["danmakuUrl"].orEmpty().trim().trimEnd('/')
        val matcherUrl = values["matcherUrl"].orEmpty().trim()
        if (!baseUrl.isHttpUrl() || !danmakuUrl.isHttpUrl() || !matcherUrl.isHttpUrl()) {
            respondJson(output, 400, JSONObject().put("ok", false).put("message", "三个服务地址都必须以 http:// 或 https:// 开头"))
            return
        }

        val oldServer = ServerConfigStore(context).load()
        ServerConfigStore(context).save(
            SavedServerConfig(
                baseUrl = baseUrl,
                rootPath = rootPath,
                username = username,
                password = newPassword.ifBlank { oldServer?.password.orEmpty() },
            ),
        )
        val danmakuStore = DanmakuSettingsStore(context)
        danmakuStore.save(danmakuStore.load().copy(baseUrl = danmakuUrl))
        MediaMatcherConfigStore(context).save(MediaMatcherConfig(matcherUrl))
        respondJson(output, 200, JSONObject().put("ok", true).put("message", "配置已保存，请在 TV 设置页点击“刷新网页配置”"))
    }

    private fun String.isHttpUrl(): Boolean = startsWith("http://", true) || startsWith("https://", true)

    private fun parseQuery(query: String): Map<String, String> = parseForm(query)

    private fun parseForm(body: String): Map<String, String> = body.split('&')
        .filter { it.isNotEmpty() }
        .associate { entry ->
            val key = URLDecoder.decode(entry.substringBefore('='), "UTF-8")
            val value = URLDecoder.decode(entry.substringAfter('=', ""), "UTF-8")
            key to value
        }

    private fun readLine(input: BufferedInputStream): String? {
        val result = StringBuilder()
        while (true) {
            val value = input.read()
            if (value == -1) return if (result.isEmpty()) null else result.toString()
            if (value == '\n'.code) return result.toString().trimEnd('\r')
            result.append(value.toChar())
            if (result.length > 16_384) throw IllegalArgumentException("请求头过长")
        }
    }

    private fun respondJson(output: BufferedOutputStream, code: Int, json: JSONObject) {
        respond(output, code, "application/json; charset=utf-8", json.toString())
    }

    private fun respond(output: BufferedOutputStream, code: Int, contentType: String, content: String) {
        val bytes = content.toByteArray(StandardCharsets.UTF_8)
        val status = when (code) {
            200 -> "OK"
            400 -> "Bad Request"
            401 -> "Unauthorized"
            403 -> "Forbidden"
            404 -> "Not Found"
            else -> "Internal Server Error"
        }
        val headers = buildString {
            append("HTTP/1.1 $code $status\r\n")
            append("Content-Type: $contentType\r\n")
            append("Content-Length: ${bytes.size}\r\n")
            append("Cache-Control: no-store\r\n")
            append("X-Content-Type-Options: nosniff\r\n")
            append("Connection: close\r\n\r\n")
        }
        output.write(headers.toByteArray(StandardCharsets.US_ASCII))
        output.write(bytes)
    }

    private val PAGE_HTML = """
        <!doctype html><html lang="zh-CN"><head><meta charset="utf-8">
        <meta name="viewport" content="width=device-width,initial-scale=1,viewport-fit=cover">
        <title>My TV 配置</title><style>
        :root{color-scheme:dark;--bg:#0e0e10;--card:#1a1a1e;--field:#24242a;--line:#393941;--text:#f2f2f2;--muted:#a2a2aa;--blue:#4c8dff;--green:#3dd68c}
        *{box-sizing:border-box}body{margin:0;background:linear-gradient(145deg,#171923,var(--bg) 45%);color:var(--text);font:16px/1.45 system-ui,-apple-system,sans-serif;min-height:100vh}
        main{width:min(720px,100%);margin:auto;padding:24px 16px 56px}h1{margin:0 0 6px;font-size:28px}.sub{color:var(--muted);margin:0 0 22px}.card{background:rgba(26,26,30,.96);border:1px solid var(--line);border-radius:14px;padding:18px;margin:14px 0;box-shadow:0 14px 36px #0004}h2{font-size:18px;margin:0 0 14px}label{display:block;color:var(--muted);font-size:13px;margin:12px 0 5px}input{width:100%;border:1px solid var(--line);border-radius:9px;background:var(--field);color:var(--text);padding:12px;font-size:16px;outline:none}input:focus{border-color:var(--blue);box-shadow:0 0 0 2px #4c8dff33}.grid{display:grid;grid-template-columns:1fr 1fr;gap:0 12px}button{width:100%;border:0;border-radius:10px;padding:13px 16px;font-weight:700;font-size:16px;background:var(--blue);color:white;margin-top:10px}button:disabled{opacity:.6}.msg{min-height:24px;text-align:center;margin-top:12px;color:var(--green)}.warn{font-size:13px;color:var(--muted);padding:10px 12px;border-left:3px solid #e5a84b;background:#e5a84b12;border-radius:5px}@media(max-width:520px){.grid{grid-template-columns:1fr}main{padding-top:18px}}
        </style></head><body><main><h1>My TV 配置</h1><p class="sub">在手机或电脑上修改电视端服务配置</p>
        <p class="warn">请先在电视设置中开启网页配置，并输入电视上显示的 PIN。页面不会显示已保存的 OpenList 密码；密码留空表示保持不变。</p>
        <form id="form">
        <section class="card"><h2>访问校验</h2>
        <label>电视显示的 PIN</label><input name="pin" inputmode="numeric" maxlength="6" autocomplete="one-time-code" required>
        <input type="hidden" name="csrf">
        <button id="unlock" type="button">读取电视配置</button></section>
        <section class="card"><h2>OpenList</h2>
        <label>服务器地址</label><input name="openlistBaseUrl" required placeholder="http://192.168.1.8:5244">
        <div class="grid"><div><label>用户名</label><input name="openlistUsername"></div><div><label>密码</label><input type="password" name="openlistPassword" placeholder="留空保持原密码"></div></div>
        <label>默认路径</label><input name="openlistRootPath" required placeholder="/"></section>
        <section class="card"><h2>弹幕服务</h2><label>自定义弹幕地址</label><input name="danmakuUrl" required></section>
        <section class="card"><h2>刮削服务</h2><label>MediaMatcher 地址（可包含 token）</label><input name="matcherUrl" required></section>
        <button id="save" type="submit">保存到电视</button><div class="msg" id="msg"></div></form>
        <script>
        const f=document.querySelector('#form'),m=document.querySelector('#msg'),b=document.querySelector('#save'),u=document.querySelector('#unlock');
        async function load(){m.textContent='正在读取…';try{const pin=f.pin.value.trim();const c=await fetch('/api/config',{cache:'no-store',headers:{'X-Pin':pin}}).then(r=>r.json());if(!c.ok){m.style.color='#ff6b6b';m.textContent=c.message||'读取失败';return}f.csrf.value=c.csrf||'';for(const [k,v] of Object.entries(c)){const e=f.elements[k];if(e&&typeof v==='string'&&k!=='csrf')e.value=v}m.style.color='var(--green)';m.textContent='已读取电视配置'}catch(e){m.style.color='#ff6b6b';m.textContent='读取配置失败：'+e.message}}
        u.addEventListener('click',load);
        f.addEventListener('submit',async e=>{e.preventDefault();b.disabled=true;m.textContent='正在保存…';try{const r=await fetch('/api/config',{method:'POST',headers:{'Content-Type':'application/x-www-form-urlencoded;charset=UTF-8','X-Pin':f.pin.value.trim()},body:new URLSearchParams(new FormData(f))});const j=await r.json();m.style.color=j.ok?'var(--green)':'#ff6b6b';m.textContent=j.message||'保存完成'}catch(e){m.style.color='#ff6b6b';m.textContent='保存失败：'+e.message}finally{b.disabled=false}});
        </script></main></body></html>
    """.trimIndent()
}
