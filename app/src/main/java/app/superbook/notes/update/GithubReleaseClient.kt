package app.superbook.notes.update

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.net.HttpURLConnection
import java.net.URL

class GithubReleaseClient(
    private val json: Json = Json { ignoreUnknownKeys = true },
) {
    suspend fun fetchLatest(): GithubRelease? = withContext(Dispatchers.IO) {
        val connection = (URL(LATEST_RELEASE_URL).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 30_000
            requestMethod = "GET"
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", "Superbook-Android/${app.superbook.notes.BuildConfig.VERSION_NAME}")
        }
        try {
            when (connection.responseCode) {
                HttpURLConnection.HTTP_NOT_FOUND -> null
                in 200..299 -> {
                    val text = connection.inputStream.bufferedReader().use { it.readText() }
                    json.decodeFromString<GithubRelease>(text)
                }
                else -> throw IllegalStateException("GitHub 返回 ${connection.responseCode}")
            }
        } finally {
            connection.disconnect()
        }
    }

    suspend fun checkForUpdate(): UpdateCheckResult = withContext(Dispatchers.IO) {
        runCatching {
            val release = fetchLatest()
            if (release == null) UpdateCheckResult.NoPublishedRelease
            else UpdateReleaseParser.evaluate(release)
        }.getOrElse { UpdateCheckResult.Error(it.message ?: "检查更新失败") }
    }

    companion object {
        const val LATEST_RELEASE_URL =
            "https://api.github.com/repos/zc3307511755/NOTbook/releases/latest"
    }
}