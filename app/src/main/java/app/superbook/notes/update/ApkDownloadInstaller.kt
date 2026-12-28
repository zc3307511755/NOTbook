package app.superbook.notes.update

import android.app.Activity
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

class ApkDownloadInstaller(private val context: Context) {

    fun canInstallPackages(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else {
            true
        }
    }

    fun buildInstallPermissionIntent(): Intent? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return null
        return Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).apply {
            data = Uri.parse("package:${context.packageName}")
        }
    }

    suspend fun downloadApk(
        url: String,
        versionName: String,
        fallbackApiUrl: String = "",
    ): File = withContext(Dispatchers.IO) {
        val safeName = versionName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        val dir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.cacheDir
        dir.mkdirs()
        val file = File(dir, "superbook-update-$safeName.apk")
        if (file.exists()) file.delete()
        try {
            try {
                downloadOnce(url, file, githubDownloadHeaders())
            } catch (primary: Exception) {
                if (fallbackApiUrl.isBlank() || fallbackApiUrl == url) throw primary
                if (file.exists()) file.delete()
                downloadOnce(fallbackApiUrl, file, githubApiAssetHeaders())
            }
            val header = ByteArray(4)
            val read = file.inputStream().use { it.read(header) }
            if (file.length() < 1024 || read < 4 || !UpdateReleaseParser.hasZipMagic(header)) {
                throw IllegalStateException("下载的文件不是有效的安装包")
            }
            val flags = signingFlags()
            val archive = context.packageManager.getPackageArchiveInfo(file.absolutePath, flags)
            if (archive == null || archive.packageName != context.packageName) {
                throw IllegalStateException("下载的安装包不是 Superbook")
            }
            archive.applicationInfo?.sourceDir = file.absolutePath
            archive.applicationInfo?.publicSourceDir = file.absolutePath
            val installed = context.packageManager.getPackageInfo(context.packageName, flags)
            val downloadedCode = if (Build.VERSION.SDK_INT >= 28) archive.longVersionCode else archive.versionCode.toLong()
            val currentCode = if (Build.VERSION.SDK_INT >= 28) installed.longVersionCode else installed.versionCode.toLong()
            if (downloadedCode <= currentCode) {
                throw IllegalStateException("下载的安装包不是更新的版本")
            }
            if (!ApkSignatures.sameSigners(signerBytes(archive), signerBytes(installed))) {
                throw IllegalStateException(ApkSignatures.MISMATCH_MESSAGE)
            }
            file
        } catch (t: Throwable) {
            file.delete()
            throw t
        }
    }

    fun startInstall(activity: Activity, apkFile: File) {
        val uri = FileProvider.getUriForFile(
            activity,
            "${activity.packageName}.files",
            apkFile,
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            clipData = ClipData.newRawUri("superbook-update", uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        activity.startActivity(intent)
    }

    private fun downloadOnce(url: String, file: File, headers: Map<String, String>) {
        UpdateHttp.downloadToFile(
            startUrl = url,
            destination = file,
            headers = headers,
            connectTimeoutMs = 20_000,
            readTimeoutMs = 300_000,
        )
    }

    private fun githubDownloadHeaders(): Map<String, String> = mapOf(
        "Accept" to "application/octet-stream, application/vnd.android.package-archive, */*",
        "User-Agent" to UpdateHttp.USER_AGENT_PREFIX,
    )

    private fun githubApiAssetHeaders(): Map<String, String> = mapOf(
        "Accept" to "application/octet-stream",
        "User-Agent" to UpdateHttp.USER_AGENT_PREFIX,
        "X-GitHub-Api-Version" to "2022-11-28",
    )

    private fun signingFlags(): Int {
        return if (Build.VERSION.SDK_INT >= 28) {
            PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            @Suppress("DEPRECATION")
            PackageManager.GET_SIGNATURES
        }
    }

    private fun signerBytes(info: PackageInfo): List<ByteArray> {
        val signatures: Array<Signature>? = if (Build.VERSION.SDK_INT >= 28) {
            info.signingInfo?.apkContentsSigners
        } else {
            @Suppress("DEPRECATION")
            info.signatures
        }
        return signatures?.map { it.toByteArray() }.orEmpty()
    }
}

object ApkSignatures {
    const val MISMATCH_MESSAGE =
        "安装包签名与当前应用不一致，无法覆盖安装。请先备份笔记，卸载后再安装新版本。"

    fun sameSigners(downloaded: List<ByteArray>, installed: List<ByteArray>): Boolean {
        if (downloaded.isEmpty() || installed.isEmpty()) return false
        if (downloaded.size != installed.size) return false
        return downloaded.all { left -> installed.any { right -> left.contentEquals(right) } } &&
            installed.all { right -> downloaded.any { left -> right.contentEquals(left) } }
    }
}
