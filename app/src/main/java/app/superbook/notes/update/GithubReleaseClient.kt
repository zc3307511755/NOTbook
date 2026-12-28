package app.superbook.notes.update

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.net.HttpURLConnection

class GithubReleaseClient(
    private val json: Json = Json { ignoreUnknownKeys = true },
    private val latestReleaseUrl: String = LATEST_RELEASE_URL,
    private val urlPolicy: UpdateHttp.UrlPolicy = UpdateHttp.githubHttpsPolicy,
) {
    suspend fun fetchLatest(): GithubRelease? = withContext(Dispatchers.IO) {
        val connection = UpdateHttp.openFollowingRedirects(
            startUrl = latestReleaseUrl,
            headers = mapOf(
                "Accept" to "application/vnd.github+json",
                "User-Agent" to "${UpdateHttp.USER_AGENT_PREFIX}/${app.superbook.notes.BuildConfig.VERSION_NAME}",
                "X-GitHub-Api-Version" to "2022-11-28",
            ),
            connectTimeoutMs = 15_000,
            readTimeoutMs = 30_000,
            policy = urlPolicy,
        )
        try {
            when (val code = UpdateHttp.responseCode(connection)) {
                HttpURLConnection.HTTP_NOT_FOUND -> null
                in 200..299 -> {
                    val text = connection.inputStream.bufferedReader().use { it.readText() }
                    json.decodeFromString<GithubRelease>(text)
                }
                else -> throw UpdateHttp.httpFailure("检查更新", code)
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
        }.getOrElse { UpdateCheckResult.Error(UpdateHttp.userMessage(it)) }
    }

    companion object {
        const val LATEST_RELEASE_URL =
            "https://api.github.com/repos/zc3307511755/NOTbook/releases/latest"
        const val RELEASE_DOWNLOAD_PREFIX =
            "https://github.com/zc3307511755/NOTbook/releases/download/"
    }
}
