package com.mytv.core.datastore

import android.content.Context
import android.net.wifi.WifiManager
import java.net.DatagramPacket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.MulticastSocket
import java.net.NetworkInterface
import java.net.SocketException
import java.util.Collections
import java.util.UUID
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException

/**
 * DIAL (Discovery and Launch) 投屏设备发现协议。
 *
 * 实现要点：
 * 1. 监听 UDP 端口（默认 1900）接收 SSDP M-SEARCH 广播
 * 2. 响应 M-SEARCH 请求，通过 LOCATION 头告知设备描述 XML 地址
 * 3. HTTP GET /dial 端点（由 ConfigWebServer 提供）返回设备描述 XML
 *
 * 参考：https://dialegance.github.io/dial/
 */
object DialServer {
    const val SSDP_PORT = 1900
    const val DEVICE_NAME = "MyTV"
    const val DEVICE_MANUFACTURER = "MyTV"

    private const val DIAL_DEVICE_TYPE = "urn:dial-multiscreen-org:device:dial:1"
    private const val DIAL_ST = "urn:dial-multiscreen-org:schemas:dial:device:1.0"

    private val executor = Executors.newCachedThreadPool()
    private val ssdpGroup: InetAddress = InetAddress.getByName("239.255.255.250")

    /** UDN / 01-NLS 按规范应在一次启动周期内保持稳定。 */
    private val udn = "uuid:${UUID.randomUUID()}"
    private val bootId = UUID.randomUUID().toString()

    @Volatile private var ssdpSocket: MulticastSocket? = null
    @Volatile private var running = false
    private var multicastLock: WifiManager.MulticastLock? = null

    /**
     * 启动 DIAL 服务。重复调用无副作用。
     */
    fun start(context: Context) {
        synchronized(this) {
            if (running) return
            running = true
            // 部分 Android 设备默认过滤组播包，不持有锁收不到 M-SEARCH
            multicastLock = (context.applicationContext
                .getSystemService(Context.WIFI_SERVICE) as? WifiManager)
                ?.createMulticastLock("MyTV-DIAL")?.apply { setReferenceCounted(false); acquire() }
        }
        executor.execute {
            var socket: MulticastSocket? = null
            try {
                socket = MulticastSocket(null).apply {
                    // reuseAddress 必须在 bind 前设置，否则同端口多 socket 会失败
                    reuseAddress = true
                    bind(java.net.InetSocketAddress(SSDP_PORT))
                    @Suppress("DEPRECATION")
                    joinGroup(ssdpGroup)
                }
                ssdpSocket = socket
                readLoop(socket)
            } catch (_: Exception) {
                // SSDP 启动失败，静默处理；投屏仍可通过直连 IP 使用
            } finally {
                socket?.let { closeQuietly(it) }
                ssdpSocket = null
                synchronized(this) { running = false }
            }
        }
    }

    /**
     * 停止 DIAL 服务。
     */
    fun stop() {
        val socket: MulticastSocket?
        synchronized(this) {
            socket = ssdpSocket
            ssdpSocket = null
            running = false
        }
        socket?.let { closeQuietly(it) }
        multicastLock?.let {
            if (it.isHeld) it.release()
        }
        multicastLock = null
    }

    private fun closeQuietly(socket: MulticastSocket) {
        try {
            socket.leaveGroup(ssdpGroup)
        } catch (_: Exception) {
        }
        try {
            socket.close()
        } catch (_: Exception) {
        }
    }

    private fun readLoop(socket: MulticastSocket) {
        val buffer = ByteArray(4096)
        while (!socket.isClosed) {
            val packet = DatagramPacket(buffer, buffer.size)
            try {
                socket.receive(packet)
            } catch (_: SocketException) {
                break // stop() 关闭了 socket
            } catch (_: Exception) {
                continue
            }
            // 先拷贝数据再交给线程池，避免 buffer 复用竞争
            val request = String(packet.data, 0, packet.length)
            val address = packet.address
            val port = packet.port
            try {
                executor.execute { handleSSDPRequest(request, address, port) }
            } catch (_: RejectedExecutionException) {
            }
        }
    }

    private fun handleSSDPRequest(request: String, address: InetAddress, port: Int) {
        if (!request.startsWith("M-SEARCH", ignoreCase = true)) return

        val headers = request.lines()
            .filter { it.contains(':') }
            .associate { line ->
                line.substringBefore(':').trim().lowercase() to line.substringAfter(':', "").trim()
            }
        val st = headers["st"]
        val matchesDial = st.equals("ssdp:all", true) ||
            st.equals(DIAL_ST, true) ||
            st.equals(DIAL_DEVICE_TYPE, true)
        if (!matchesDial) return

        val localIp = localIpAddress() ?: return
        val mxSeconds = headers["mx"]?.toIntOrNull()?.coerceIn(1, 5) ?: 2
        // 按 MX 随机延迟，避免 M-SEARCH 风暴时响应集中
        try {
            Thread.sleep((Math.random() * mxSeconds * 1000).toLong())
        } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
            return
        }

        val response = buildString {
            append("HTTP/1.1 200 OK\r\n")
            append("CACHE-CONTROL: max-age=1800\r\n")
            append("EXT:\r\n")
            append("LOCATION: http://$localIp:${ConfigWebServer.PORT}/dial\r\n")
            append("SERVER: Android/UPnP/1.0 MyTV/1.0\r\n")
            append("ST: $DIAL_ST\r\n")
            append("USN: $udn::$DIAL_ST\r\n")
            append("OPT: \"http://schemas.upnp.org/upnp/1/0/\"; ns=01\r\n")
            append("01-NLS: $bootId\r\n")
            append("\r\n")
        }

        val socket = ssdpSocket ?: return
        try {
            socket.send(DatagramPacket(response.toByteArray(), response.length, address, port))
        } catch (_: Exception) {
        }
    }

    /** 取本机局域网 IPv4（排除回环 / 链路本地地址），失败返回 null。 */
    fun localIpAddress(): String? = try {
        Collections.list(NetworkInterface.getNetworkInterfaces())
            .filter { it.isUp && !it.isLoopback }
            .flatMap { Collections.list(it.inetAddresses) }
            .filterIsInstance<Inet4Address>()
            .firstOrNull { !it.isLoopbackAddress && !it.isLinkLocalAddress }
            ?.hostAddress
    } catch (_: Exception) {
        null
    }

    /**
     * 返回 DIAL 设备描述 XML。
     */
    fun getDialXml(): String = """
        <?xml version="1.0" encoding="UTF-8"?>
        <root xmlns="urn:dial-multiscreen-org:schemas:dial" dialVer="2.1">
            <device>
                <deviceType>$DIAL_DEVICE_TYPE</deviceType>
                <friendlyName>$DEVICE_NAME</friendlyName>
                <manufacturer>$DEVICE_MANUFACTURER</manufacturer>
                <modelDescription>MyTV Android TV Receiver</modelDescription>
                <modelName>MyTV</modelName>
                <modelNumber>1.0</modelNumber>
                <UDN>$udn</UDN>
            </device>
        </root>
    """.trimIndent()
}
