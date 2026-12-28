package app.superbook.notes.migration

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.security.KeyPair
import java.util.concurrent.atomic.AtomicBoolean
import javax.crypto.SecretKey
import kotlin.concurrent.thread

class MigrationServer(
    private val onPayload: suspend (ByteArray) -> Unit,
    private val onStatus: (String) -> Unit,
) {
    private val json = Json { ignoreUnknownKeys = true }
    private var server: ServerSocket? = null
    private val running = AtomicBoolean(false)
    lateinit var keyPair: KeyPair
        private set
    lateinit var offer: MigrationOffer
        private set
    @Volatile
    private var sessionKey: SecretKey? = null

    fun start(): MigrationOffer {
        keyPair = MigrationCrypto.generateKeyPair()
        val socket = ServerSocket(0)
        server = socket
        running.set(true)
        val pin = (100000..999999).random().toString()
        offer = MigrationOffer(
            host = localIpv4() ?: "127.0.0.1",
            port = socket.localPort,
            pub = MigrationCrypto.encodePublic(keyPair.public),
            pin = pin,
        )
        thread(name = "superbook-migrate-server", isDaemon = true) {
            onStatus("等待对方连接")
            while (running.get()) {
                try {
                    val client = socket.accept()
                    handle(client)
                } catch (_: Exception) {
                    if (!running.get()) break
                }
            }
        }
        return offer
    }

    fun stop() {
        running.set(false)
        runCatching { server?.close() }
    }

    private fun handle(socket: Socket) {
        socket.use { client ->
            val input = BufferedInputStream(client.getInputStream())
            val output = BufferedOutputStream(client.getOutputStream())
            val request = readHttp(input) ?: return
            when {
                request.path.startsWith("/hello") -> {
                    val body = json.decodeFromString<HelloRequest>(request.body.decodeToString())
                    if (body.pin != offer.pin) {
                        writeHttp(output, 403, """{"ok":false,"error":"配对码不正确"}""")
                        onStatus("配对失败")
                        return
                    }
                    val peer = MigrationCrypto.decodePublic(body.pub)
                    sessionKey = MigrationCrypto.deriveSessionKey(keyPair.private, peer, offer.pin)
                    writeHttp(output, 200, """{"ok":true,"fp":"${MigrationCrypto.fingerprint(keyPair.public)}"}""")
                    onStatus("已配对，等待数据")
                }
                request.path.startsWith("/upload") -> {
                    val key = sessionKey
                    if (key == null) {
                        writeHttp(output, 401, """{"ok":false}""")
                        return
                    }
                    onStatus("正在接收加密数据")
                    val plain = MigrationCrypto.decrypt(request.body, key)
                    try {
                        kotlinx.coroutines.runBlocking { onPayload(plain) }
                        writeHttp(output, 200, """{"ok":true}""")
                        onStatus("迁移完成")
                    } catch (e: Exception) {
                        writeHttp(output, 500, """{"ok":false}""")
                        onStatus("迁移失败：${e.message ?: "无法写入数据"}")
                    }
                }
                else -> writeHttp(output, 404, """{"ok":false}""")
            }
        }
    }

    private data class HttpReq(val path: String, val body: ByteArray)

    private fun readHttp(input: BufferedInputStream): HttpReq? {
        val header = StringBuilder()
        var prev = 0
        while (true) {
            val b = input.read()
            if (b < 0) return null
            header.append(b.toChar())
            if (prev == '\r'.code && b == '\n'.code && header.endsWith("\r\n\r\n")) break
            prev = b
            if (header.length > 16_384) return null
        }
        val text = header.toString()
        val first = text.lineSequence().first()
        val path = first.split(" ").getOrNull(1) ?: "/"
        val length = Regex("Content-Length:\\s*(\\d+)", RegexOption.IGNORE_CASE).find(text)?.groupValues?.get(1)?.toInt() ?: 0
        if (length < 0 || length > 200 * 1024 * 1024) return null
        val body = ByteArray(length)
        var read = 0
        while (read < length) {
            val n = input.read(body, read, length - read)
            if (n < 0) break
            read += n
        }
        if (read < length) return null
        return HttpReq(path, body)
    }

    private fun writeHttp(output: BufferedOutputStream, code: Int, body: String) {
        val bytes = body.encodeToByteArray()
        val header = "HTTP/1.1 $code OK\r\nContent-Type: application/json\r\nContent-Length: ${bytes.size}\r\nConnection: close\r\n\r\n"
        output.write(header.encodeToByteArray())
        output.write(bytes)
        output.flush()
    }

    companion object {
        fun localIpv4(): String? {
            val interfaces = NetworkInterface.getNetworkInterfaces() ?: return null
            for (nif in interfaces) {
                if (!nif.isUp || nif.isLoopback) continue
                for (addr in nif.inetAddresses) {
                    if (addr is Inet4Address && !addr.isLoopbackAddress) return addr.hostAddress
                }
            }
            return null
        }
    }
}

@kotlinx.serialization.Serializable
data class HelloRequest(val pub: String, val pin: String)
