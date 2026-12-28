package app.superbook.notes.update

import app.superbook.notes.BuildConfig

object UpdateReleaseParser {
    private val versionCodePattern = Regex("""versionCode\s*[:=]\s*(\d+)""", RegexOption.IGNORE_CASE)
    private val semverPattern = Regex("""(\d+)\.(\d+)\.(\d+)""")

    fun evaluate(release: GithubRelease?): UpdateCheckResult {
        if (release == null) return UpdateCheckResult.NoPublishedRelease
        if (release.draft || release.prerelease) return UpdateCheckResult.NoPublishedRelease
        val apk = pickApkAsset(release.assets)
            ?: return UpdateCheckResult.Error("这个版本没有可安装的 APK")
        val versionName = normalizeTag(release.tagName).ifBlank { normalizeTag(release.name) }
        if (versionName.isBlank()) return UpdateCheckResult.Error("无法识别发布版本号")
        val apkUrl = resolveDownloadUrl(release, apk)
            ?: return UpdateCheckResult.Error("这个版本没有可下载的安装包地址")
        val remoteCode = parseVersionCode(release.body)
        val newer = when {
            remoteCode != null -> remoteCode > BuildConfig.VERSION_CODE
            else -> compareSemver(versionName, BuildConfig.VERSION_NAME) > 0
        }
        if (!newer) return UpdateCheckResult.UpToDate
        return UpdateCheckResult.Available(
            versionName = versionName,
            versionCode = remoteCode,
            displayTitle = release.name.ifBlank { versionName },
            releaseNotes = release.body.orEmpty().trim(),
            apkUrl = apkUrl,
            apkSizeBytes = apk.size,
            apkApiUrl = apk.apiUrl,
        )
    }

    fun pickApkAsset(assets: List<GithubReleaseAsset>): GithubReleaseAsset? {
        val apks = assets.filter { asset ->
            asset.name.endsWith(".apk", ignoreCase = true) &&
                (asset.browserDownloadUrl.isNotBlank() || asset.apiUrl.isNotBlank() || asset.name.isNotBlank())
        }
        if (apks.isEmpty()) return null
        return apks.firstOrNull { it.name.contains("superbook", ignoreCase = true) }
            ?: apks.minByOrNull { it.name.length }
    }

    fun resolveDownloadUrl(release: GithubRelease, asset: GithubReleaseAsset): String? {
        if (asset.browserDownloadUrl.isNotBlank()) return asset.browserDownloadUrl
        val tag = release.tagName.trim().ifBlank {
            normalizeTag(release.name).takeIf { it.isNotBlank() }?.let { "v$it" }.orEmpty()
        }
        if (tag.isNotBlank() && asset.name.isNotBlank()) {
            return GithubReleaseClient.RELEASE_DOWNLOAD_PREFIX + tag + "/" + asset.name
        }
        return asset.apiUrl.takeIf { it.isNotBlank() }
    }

    fun normalizeTag(raw: String): String {
        return raw.trim().removePrefix("v").removePrefix("V")
    }

    fun parseVersionCode(body: String?): Int? {
        val match = body?.let { versionCodePattern.find(it) } ?: return null
        return match.groupValues.getOrNull(1)?.toIntOrNull()
    }

    fun hasZipMagic(header: ByteArray): Boolean {
        return header.size >= 4 &&
            header[0] == 'P'.code.toByte() &&
            header[1] == 'K'.code.toByte() &&
            header[2] == 3.toByte() &&
            header[3] == 4.toByte()
    }

    fun compareSemver(a: String, b: String): Int {
        val pa = parseParts(a)
        val pb = parseParts(b)
        for (i in 0 until 3) {
            val diff = pa[i] - pb[i]
            if (diff != 0) return diff
        }
        return 0
    }

    private fun parseParts(version: String): IntArray {
        val match = semverPattern.find(normalizeTag(version)) ?: return intArrayOf(0, 0, 0)
        return intArrayOf(
            match.groupValues[1].toIntOrNull() ?: 0,
            match.groupValues[2].toIntOrNull() ?: 0,
            match.groupValues[3].toIntOrNull() ?: 0,
        )
    }
}
