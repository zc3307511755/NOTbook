package app.superbook.notes

import app.superbook.notes.update.GithubReleaseClient
import app.superbook.notes.update.UpdateCheckResult
import app.superbook.notes.update.UpdateHttp
import app.superbook.notes.update.UpdateReleaseParser
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.BufferedReader
import java.io.File
import java.io.FileNotFoundException
import java.io.InputStreamReader
import java.net.ServerSocket
import java.net.Socket
import java.net.URL
import java.util.concurrent.Executors
import kotlin.concurrent.thread

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class UpdateHttpTest {
    private lateinit var server: TinyHttpServer
    private lateinit var base: String
    private val localPolicy = UpdateHttp.UrlPolicy { url ->
        url.host == "127.0.0.1" || url.host == "localhost"
    }

    @Before
    fun startServer() {
        server = TinyHttpServer()
        server.start()
        base = "http://127.0.0.1:${server.port}"
        server.handler = { request ->
            when (request.path) {
                "/latest" -> TinyHttpResponse(
                    200,
                    "application/json",
                    """
                    {
                      "tag_name": "v9.0.0",
                      "name": "Superbook 9",
                      "draft": false,
                      "prerelease": false,
                      "body": "versionCode: 90",
                      "assets": [
                        {
                          "url": "$base/api-asset",
                          "name": "superbook-9.0.0.apk",
                          "size": 2048,
                          "browser_download_url": "$base/apk"
                        }
                      ]
                    }
                    """.trimIndent().toByteArray(),
                )
                "/missing" -> TinyHttpResponse(404, "application/json", """{"message":"Not Found"}""".toByteArray())
                "/apk" -> TinyHttpResponse(302, "text/plain", ByteArray(0), location = "$base/cdn/superbook.apk")
                "/cdn/superbook.apk" -> TinyHttpResponse(
                    200,
                    "application/vnd.android.package-archive",
                    ByteArray(2048) { index -> if (index < 4) byteArrayOf(0x50, 0x4B, 0x03, 0x04)[index] else 1 },
                )
                "/api-asset" -> {
                    if (request.accept.contains("application/octet-stream")) {
                        TinyHttpResponse(302, "text/plain", ByteArray(0), location = "$base/cdn/superbook.apk")
                    } else {
                        TinyHttpResponse(200, "application/json", """{"message":"metadata"}""".toByteArray())
                    }
                }
                else -> TinyHttpResponse(404, "text/plain", "missing".toByteArray())
            }
        }
    }

    @After
    fun stopServer() {
        server.stop()
    }

    @Test
    fun download_followsGithubStyleRedirect() {
        val file = File.createTempFile("superbook-update", ".apk")
        try {
            UpdateHttp.downloadToFile(
                startUrl = "$base/apk",
                destination = file,
                headers = mapOf("User-Agent" to "Superbook-Android"),
                connectTimeoutMs = 5_000,
                readTimeoutMs = 5_000,
                policy = localPolicy,
            )
            assertThat(file.length()).isEqualTo(2048)
            val header = file.inputStream().use { input ->
                ByteArray(4).also { input.read(it) }
            }
            assertThat(UpdateReleaseParser.hasZipMagic(header)).isTrue()
        } finally {
            file.delete()
        }
    }

    @Test
    fun missingRelease_mapsToNoPublishedRelease() = runBlocking {
        val client = GithubReleaseClient(
            latestReleaseUrl = "$base/missing",
            urlPolicy = localPolicy,
        )
        assertThat(client.checkForUpdate()).isEqualTo(UpdateCheckResult.NoPublishedRelease)
    }

    @Test
    fun latestRelease_exposesRedirectingApkUrl() = runBlocking {
        val client = GithubReleaseClient(
            latestReleaseUrl = "$base/latest",
            urlPolicy = localPolicy,
        )
        val result = client.checkForUpdate()
        assertThat(result).isInstanceOf(UpdateCheckResult.Available::class.java)
        val available = result as UpdateCheckResult.Available
        assertThat(available.apkUrl).isEqualTo("$base/apk")
        assertThat(available.apkApiUrl).isEqualTo("$base/api-asset")
    }

    @Test
    fun userMessage_hidesBare404() {
        assertThat(UpdateHttp.userMessage(FileNotFoundException("404"))).isEqualTo("找不到更新文件")
        assertThat(UpdateHttp.userMessage(FileNotFoundException("https://github.com/missing.apk")))
            .isEqualTo("找不到更新文件")
        assertThat(UpdateHttp.httpFailure("下载", 404).message).doesNotContain("404")
        assertThat(
            UpdateHttp.githubHttpsPolicy.allowed(
                URL("https://github.com/zc3307511755/NOTbook/releases/download/v1.1.0/superbook-1.1.0.apk"),
            ),
        ).isTrue()
        assertThat(UpdateHttp.githubHttpsPolicy.allowed(URL("https://release-assets.githubusercontent.com/file"))).isTrue()
        assertThat(UpdateHttp.githubHttpsPolicy.allowed(URL("http://github.com/file"))).isFalse()
    }
}

private data class TinyHttpRequest(val path: String, val accept: String)

private data class TinyHttpResponse(
    val code: Int,
    val contentType: String,
    val body: ByteArray,
    val location: String? = null,
)

private class TinyHttpServer {
    private val socket = ServerSocket(0)
    private val executor = Executors.newCachedThreadPool()
    @Volatile private var running = true
    var handler: (TinyHttpRequest) -> TinyHttpResponse = {
        TinyHttpResponse(404, "text/plain", ByteArray(0))
    }
    val port: Int get() = socket.localPort

    fun start() {
        thread(name = "tiny-http", isDaemon = true) {
            while (running) {
                val client = try {
                    socket.accept()
                } catch (_: Exception) {
                    break
                }
                executor.execute { handle(client) }
            }
        }
    }

    fun stop() {
        running = false
        socket.close()
        executor.shutdownNow()
    }

    private fun handle(client: Socket) {
        client.use { socket ->
            val reader = BufferedReader(InputStreamReader(socket.getInputStream()))
            val requestLine = reader.readLine().orEmpty()
            val path = requestLine.split(" ").getOrNull(1)?.substringBefore("?") ?: "/"
            var accept = ""
            while (true) {
                val line = reader.readLine() ?: break
                if (line.isEmpty()) break
                if (line.startsWith("Accept:", ignoreCase = true)) {
                    accept = line.substringAfter(":").trim()
                }
            }
            val response = handler(TinyHttpRequest(path, accept))
            val reason = when (response.code) {
                200 -> "OK"
                302 -> "Found"
                404 -> "Not Found"
                else -> "OK"
            }
            val headers = buildString {
                append("HTTP/1.1 ${response.code} $reason\r\n")
                append("Content-Type: ${response.contentType}\r\n")
                append("Content-Length: ${response.body.size}\r\n")
                if (!response.location.isNullOrBlank()) {
                    append("Location: ${response.location}\r\n")
                }
                append("Connection: close\r\n\r\n")
            }
            socket.getOutputStream().use { output ->
                output.write(headers.toByteArray())
                output.write(response.body)
                output.flush()
            }
        }
    }
}
