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
import java.util.Collections
import java.util.concurrent.Executors

/**
 * 局域网配置页：App 进程存活时监听 [PORT]，供同一局域网内的手机/电脑修改配置。
 *
 * 页面不会返回已保存的 OpenList 密码；密码输入框留空表示保留原密码。
 */
object ConfigWebServer {
    const val PORT = 8090

    private val executor = Executors.newCachedThreadPool()
    @Volatile private var serverSocket: ServerSocket? = null
    @Volatile private var lastError: String? = null

    @Synchronized
    fun start(context: Context) {
        if (serverSocket?.isClosed == false) return
        val appContext = context.applicationContext
        try {
            val socket = ServerSocket().apply {
                reuseAddress = true
                bind(InetSocketAddress(PORT))
            }
            serverSocket = socket
            lastError = null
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
        }
    }

    fun statusText(): String = lastError?.let { "网页配置服务不可用：$it" }
        ?: accessUrls().firstOrNull()?.let { "网页配置：$it" }
        ?: "网页配置：http://电视IP:$PORT"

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

    private fun handleClient(context: Context, socket: java.net.Socket) {
        socket.use { client ->
            client.soTimeout = 5_000
            val input = BufferedInputStream(client.getInputStream())
            val output = BufferedOutputStream(client.getOutputStream())
            try {
                val requestLine = readLine(input) ?: return
                val parts = requestLine.split(' ')
                if (parts.size < 2) return
                val method = parts[0].uppercase()
                val target = parts[1].substringBefore('?')
                var contentLength = 0
                while (true) {
                    val line = readLine(input) ?: break
                    if (line.isEmpty()) break
                    if (line.startsWith("Content-Length:", ignoreCase = true)) {
                        contentLength = line.substringAfter(':').trim().toIntOrNull() ?: 0
                    }
                }
                val body = if (contentLength > 0) {
                    val bytes = ByteArray(contentLength)
                    var offset = 0
                    while (offset < contentLength) {
                        val count = input.read(bytes, offset, contentLength - offset)
                        if (count <= 0) break
                        offset += count
                    }
                    String(bytes, 0, offset, StandardCharsets.UTF_8)
                } else ""

                when {
                    method == "GET" && target == "/" -> respond(output, 200, "text/html; charset=utf-8", PAGE_HTML)
                    method == "GET" && target == "/api/config" -> respondJson(output, 200, loadConfigJson(context))
                    method == "POST" && target == "/api/config" -> saveConfig(context, body, output)
                    else -> respondJson(output, 404, JSONObject().put("ok", false).put("message", "Not found"))
                }
            } catch (e: Exception) {
                respondJson(output, 500, JSONObject().put("ok", false).put("message", e.message ?: "保存失败"))
            } finally {
                try { output.flush() } catch (_: Exception) {}
            }
        }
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

    private fun saveConfig(context: Context, body: String, output: BufferedOutputStream) {
        val values = parseForm(body)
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
            404 -> "Not Found"
            else -> "Internal Server Error"
        }
        val headers = buildString {
            append("HTTP/1.1 $code $status\r\n")
            append("Content-Type: $contentType\r\n")
            append("Content-Length: ${bytes.size}\r\n")
            append("Cache-Control: no-store\r\n")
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
        <p class="warn">仅建议在可信局域网中使用。本页面不会显示已保存的 OpenList 密码；密码留空表示保持不变。</p>
        <form id="form"><section class="card"><h2>OpenList</h2>
        <label>服务器地址</label><input name="openlistBaseUrl" required placeholder="http://192.168.1.8:5244">
        <div class="grid"><div><label>用户名</label><input name="openlistUsername"></div><div><label>密码</label><input type="password" name="openlistPassword" placeholder="留空保持原密码"></div></div>
        <label>默认路径</label><input name="openlistRootPath" required placeholder="/115"></section>
        <section class="card"><h2>弹幕服务</h2><label>自定义弹幕地址</label><input name="danmakuUrl" required></section>
        <section class="card"><h2>刮削服务</h2><label>MediaMatcher 地址（可包含 ?token=）</label><input name="matcherUrl" required></section>
        <button id="save" type="submit">保存到电视</button><div class="msg" id="msg"></div></form>
        <script>
        const f=document.querySelector('#form'),m=document.querySelector('#msg'),b=document.querySelector('#save');
        async function load(){try{const c=await fetch('/api/config',{cache:'no-store'}).then(r=>r.json());for(const [k,v] of Object.entries(c)){const e=f.elements[k];if(e&&typeof v==='string')e.value=v}}catch(e){m.textContent='读取配置失败：'+e.message}}
        f.addEventListener('submit',async e=>{e.preventDefault();b.disabled=true;m.textContent='正在保存…';try{const r=await fetch('/api/config',{method:'POST',headers:{'Content-Type':'application/x-www-form-urlencoded;charset=UTF-8'},body:new URLSearchParams(new FormData(f))});const j=await r.json();m.style.color=j.ok?'var(--green)':'#ff6b6b';m.textContent=j.message||'保存完成'}catch(e){m.style.color='#ff6b6b';m.textContent='保存失败：'+e.message}finally{b.disabled=false}});load();
        </script></main></body></html>
    """.trimIndent()
}
