package app.superbook.notes.update

import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

object UpdateHttp {
    const val MAX_REDIRECTS = 8
    const val USER_AGENT_PREFIX = "Superbook-Android"

    fun interface UrlPolicy {
        fun allowed(url: URL): Boolean
    }

    val githubHttpsPolicy = UrlPolicy { url ->
        url.protocol.equals("https", ignoreCase = true) && isGithubHost(url.host)
    }

    fun isGithubHost(host: String): Boolean {
        val value = host.lowercase()
        return value == "api.github.com" ||
            value == "github.com" ||
            value.endsWith(".githubusercontent.com")
    }

    fun responseCode(connection: HttpURLConnection): Int {
        return try {
            connection.responseCode
        } catch (_: FileNotFoundException) {
            HttpURLConnection.HTTP_NOT_FOUND
        } catch (error: IOException) {
            if (looksLikeNotFound(error.message)) HttpURLConnection.HTTP_NOT_FOUND else throw error
        }
    }

    fun userMessage(error: Throwable): String {
        val raw = error.message?.trim().orEmpty()
        if (error is FileNotFoundException || looksLikeNotFound(raw) || looksLikeUrl(raw)) {
            return "找不到更新文件"
        }
        return raw.ifBlank { "更新失败" }
    }

    fun httpFailure(action: String, code: Int): IllegalStateException {
        val detail = when (code) {
            HttpURLConnection.HTTP_NOT_FOUND -> "找不到文件"
            HttpURLConnection.HTTP_FORBIDDEN -> "GitHub 拒绝访问"
            HttpURLConnection.HTTP_UNAUTHORIZED -> "需要授权"
            in 300..399 -> "下载地址跳转未完成"
            else -> "HTTP $code"
        }
        return IllegalStateException("${action}失败：$detail")
    }

    fun openFollowingRedirects(
        startUrl: String,
        headers: Map<String, String>,
        connectTimeoutMs: Int,
        readTimeoutMs: Int,
        policy: UrlPolicy = githubHttpsPolicy,
    ): HttpURLConnection {
        var current = parseUrl(startUrl)
        repeat(MAX_REDIRECTS + 1) { hop ->
            if (!policy.allowed(current)) {
                throw IOException("更新地址无效")
            }
            val connection = (current.openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = connectTimeoutMs
                readTimeout = readTimeoutMs
                requestMethod = "GET"
                headers.forEach { (key, value) -> setRequestProperty(key, value) }
            }
            val code = try {
                responseCode(connection)
            } catch (error: Exception) {
                connection.disconnect()
                throw error
            }
            if (code !in 300..399) {
                return connection
            }
            val location = connection.getHeaderField("Location")
            connection.disconnect()
            if (hop == MAX_REDIRECTS) {
                throw IOException("更新地址跳转次数过多")
            }
            current = resolveRedirect(current, location)
                ?: throw IOException("更新地址跳转无效")
        }
        throw IOException("更新地址跳转次数过多")
    }

    fun downloadToFile(
        startUrl: String,
        destination: File,
        headers: Map<String, String>,
        connectTimeoutMs: Int,
        readTimeoutMs: Int,
        policy: UrlPolicy = githubHttpsPolicy,
    ) {
        val connection = openFollowingRedirects(
            startUrl = startUrl,
            headers = headers,
            connectTimeoutMs = connectTimeoutMs,
            readTimeoutMs = readTimeoutMs,
            policy = policy,
        )
        try {
            val code = responseCode(connection)
            if (code !in 200..299) {
                throw httpFailure("下载", code)
            }
            connection.inputStream.use { input ->
                destination.outputStream().use { output -> input.copyTo(output) }
            }
        } catch (error: FileNotFoundException) {
            throw IllegalStateException(userMessage(error), error)
        } finally {
            connection.disconnect()
        }
    }

    private fun parseUrl(raw: String): URL {
        return try {
            URL(raw)
        } catch (_: Exception) {
            throw IOException("更新地址无效")
        }
    }

    private fun resolveRedirect(current: URL, location: String?): URL? {
        if (location.isNullOrBlank()) return null
        return try {
            URL(current, location.trim())
        } catch (_: Exception) {
            null
        }
    }

    private fun looksLikeNotFound(message: String?): Boolean {
        val raw = message?.trim().orEmpty()
        return raw == "404" ||
            raw.equals("Not Found", ignoreCase = true) ||
            raw.contains("HTTP 404") ||
            raw.endsWith(" 404")
    }

    private fun looksLikeUrl(message: String): Boolean {
        return message.startsWith("http://") || message.startsWith("https://")
    }
}
