package app.superbook.notes.migration

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.BufferedInputStream
import java.net.HttpURLConnection
import java.net.URL

class MigrationClient {
    private val json = Json { ignoreUnknownKeys = true }

    fun send(offer: MigrationOffer, encryptedBackup: ByteArray, backupPassword: CharArray, onStatus: (String) -> Unit) {
        onStatus("正在连接 ${offer.host}:${offer.port}")
        val pair = MigrationCrypto.generateKeyPair()
        val hello = json.encodeToString(HelloRequest(MigrationCrypto.encodePublic(pair.public), offer.pin))
        val helloResp = post("http://${offer.host}:${offer.port}/hello", hello.encodeToByteArray(), "application/json")
        require(helloResp.code in 200..299) { "配对失败，请确认同一网络和配对码" }
        val key = MigrationCrypto.deriveSessionKey(pair.private, MigrationCrypto.decodePublic(offer.pub), offer.pin)
        onStatus("正在加密传输")
        val wire = MigrationCrypto.encrypt(encryptedBackup, key)
        val upload = post("http://${offer.host}:${offer.port}/upload", wire, "application/octet-stream")
        require(upload.code in 200..299) { "传输失败（${upload.code}）" }
        onStatus("发送完成")
        backupPassword.fill('\u0000')
    }

    private data class Resp(val code: Int, val body: ByteArray)

    private fun post(url: String, body: ByteArray, contentType: String): Resp {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = 8_000
            readTimeout = 180_000
            setRequestProperty("Content-Type", contentType)
            setRequestProperty("Content-Length", body.size.toString())
        }
        conn.outputStream.use { it.write(body) }
        val code = conn.responseCode
        val stream = if (code in 200..299) conn.inputStream else conn.errorStream
        val bytes = stream?.use { BufferedInputStream(it).readBytes() } ?: ByteArray(0)
        conn.disconnect()
        return Resp(code, bytes)
    }
}
