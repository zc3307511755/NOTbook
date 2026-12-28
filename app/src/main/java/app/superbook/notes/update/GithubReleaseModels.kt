package app.superbook.notes.update

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class GithubRelease(
    @SerialName("tag_name") val tagName: String = "",
    val name: String = "",
    val body: String? = null,
    val draft: Boolean = false,
    val prerelease: Boolean = false,
    val assets: List<GithubReleaseAsset> = emptyList(),
)

@Serializable
data class GithubReleaseAsset(
    val name: String = "",
    @SerialName("browser_download_url") val browserDownloadUrl: String = "",
    val size: Long = 0,
    @SerialName("url") val apiUrl: String = "",
)

sealed class UpdateCheckResult {
    data object UpToDate : UpdateCheckResult()
    data object NoPublishedRelease : UpdateCheckResult()
    data class Available(
        val versionName: String,
        val versionCode: Int?,
        val displayTitle: String,
        val releaseNotes: String,
        val apkUrl: String,
        val apkSizeBytes: Long,
        val apkApiUrl: String = "",
    ) : UpdateCheckResult()

    data class Error(val message: String) : UpdateCheckResult()
}
