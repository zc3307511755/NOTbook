package app.superbook.notes

import app.superbook.notes.update.GithubRelease
import app.superbook.notes.update.GithubReleaseAsset
import app.superbook.notes.update.UpdateCheckResult
import app.superbook.notes.update.UpdateReleaseParser
import com.google.common.truth.Truth.assertThat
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
}