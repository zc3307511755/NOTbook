package app.superbook.notes

import app.superbook.notes.update.GithubRelease
import app.superbook.notes.update.GithubReleaseAsset
import app.superbook.notes.update.UpdateCheckResult
import app.superbook.notes.update.UpdateReleaseParser
import com.google.common.truth.Truth.assertThat
import kotlinx.serialization.json.Json
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class UpdateReleaseParserTest {

    @Test
    fun pickApk_prefersSuperbookName() {
        val assets = listOf(
            GithubReleaseAsset("notes.zip", "https://example.com/z.zip"),
            GithubReleaseAsset("superbook-debug.apk", "https://example.com/a.apk"),
            GithubReleaseAsset("other.apk", "https://example.com/b.apk"),
        )
        assertThat(UpdateReleaseParser.pickApkAsset(assets)?.name).isEqualTo("superbook-debug.apk")
    }

    @Test
    fun parseVersionCode_fromBody() {
        assertThat(UpdateReleaseParser.parseVersionCode("Fixes\nversionCode: 5")).isEqualTo(5)
    }

    @Test
    fun compareSemver_ordersCorrectly() {
        assertThat(UpdateReleaseParser.compareSemver("1.2.0", "1.1.9")).isGreaterThan(0)
        assertThat(UpdateReleaseParser.compareSemver("1.0.0", "1.0.0")).isEqualTo(0)
    }

    @Test
    fun evaluate_newerBySemver() {
        val release = GithubRelease(
            tagName = "v9.0.0",
            name = "Superbook 9",
            assets = listOf(GithubReleaseAsset("superbook.apk", "https://example.com/x.apk", size = 100)),
        )
        val result = UpdateReleaseParser.evaluate(release)
        assertThat(result).isInstanceOf(UpdateCheckResult.Available::class.java)
    }

    @Test
    fun evaluate_noApk_isError() {
        val release = GithubRelease(tagName = "v9.0.0", assets = emptyList())
        val result = UpdateReleaseParser.evaluate(release)
        assertThat(result).isInstanceOf(UpdateCheckResult.Error::class.java)
        assertThat((result as UpdateCheckResult.Error).message).contains("APK")
    }

    @Test
    fun hasZipMagic_detectsApkHeader() {
        assertThat(UpdateReleaseParser.hasZipMagic(byteArrayOf(0x50, 0x4B, 0x03, 0x04, 0))).isTrue()
        assertThat(UpdateReleaseParser.hasZipMagic("not an apk".encodeToByteArray())).isFalse()
    }

    @Test
    fun resolveDownloadUrl_buildsGithubAssetUrlWhenBrowserUrlMissing() {
        val release = GithubRelease(tagName = "v1.1.0")
        val asset = GithubReleaseAsset(name = "superbook-1.1.0.apk")
        assertThat(UpdateReleaseParser.resolveDownloadUrl(release, asset))
            .isEqualTo("https://github.com/zc3307511755/NOTbook/releases/download/v1.1.0/superbook-1.1.0.apk")
    }

    @Test
    fun parsePublishedReleaseJson_readsBrowserDownloadUrl() {
        val json = Json { ignoreUnknownKeys = true }
        val release = json.decodeFromString<GithubRelease>(PUBLISHED_LATEST_JSON)
        val apk = UpdateReleaseParser.pickApkAsset(release.assets)
        assertThat(release.tagName).isEqualTo("v1.1.0")
        assertThat(apk?.name).isEqualTo("superbook-1.1.0.apk")
        assertThat(apk?.browserDownloadUrl)
            .isEqualTo("https://github.com/zc3307511755/NOTbook/releases/download/v1.1.0/superbook-1.1.0.apk")
        assertThat(apk?.apiUrl)
            .isEqualTo("https://api.github.com/repos/zc3307511755/NOTbook/releases/assets/959112700")
        assertThat(UpdateReleaseParser.parseVersionCode(release.body)).isEqualTo(2)
    }

    companion object {
        private const val PUBLISHED_LATEST_JSON = """
            {
              "tag_name": "v1.1.0",
              "name": "Superbook 1.1.0",
              "draft": false,
              "prerelease": false,
              "body": "Superbook 1.1.0\n\nversionCode: 2\n",
              "assets": [
                {
                  "url": "https://api.github.com/repos/zc3307511755/NOTbook/releases/assets/959112700",
                  "name": "superbook-1.1.0.apk",
                  "size": 88260730,
                  "browser_download_url": "https://github.com/zc3307511755/NOTbook/releases/download/v1.1.0/superbook-1.1.0.apk"
                }
              ]
            }
        """
    }
}
