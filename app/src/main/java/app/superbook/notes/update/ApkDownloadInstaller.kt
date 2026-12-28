package app.superbook.notes.update

import android.app.Activity
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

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

    suspend fun downloadApk(url: String, versionName: String): File = withContext(Dispatchers.IO) {
        val safeName = versionName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        val dir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.cacheDir
        dir.mkdirs()
        val file = File(dir, "superbook-update-$safeName.apk")
        if (file.exists()) file.delete()
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            instanceFollowRedirects = true
            connectTimeout = 20_000
            readTimeout = 300_000
            requestMethod = "GET"
            setRequestProperty("Accept", "application/vnd.android.package-archive, application/octet-stream, */*")
            setRequestProperty("User-Agent", "Superbook-Android")
        }
        try {
            val code = connection.responseCode
            if (code !in 200..299) {
                throw IllegalStateException("下载失败（HTTP $code）")
            }
            connection.inputStream.use { input ->
                file.outputStream().use { output -> input.copyTo(output) }
            }
            val header = ByteArray(4)
            val read = file.inputStream().use { it.read(header) }
            if (file.length() < 1024 || read < 4 || !UpdateReleaseParser.hasZipMagic(header)) {
                throw IllegalStateException("下载的文件不是有效的安装包")
            }
            val archive = context.packageManager.getPackageArchiveInfo(file.absolutePath, 0)
            if (archive?.packageName != context.packageName) {
                throw IllegalStateException("下载的安装包不是 Superbook")
            }
            file
        } catch (t: Throwable) {
            file.delete()
            throw t
        } finally {
            connection.disconnect()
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
}
