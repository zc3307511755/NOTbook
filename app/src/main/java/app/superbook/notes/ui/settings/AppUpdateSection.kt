package app.superbook.notes.ui.settings

import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.superbook.notes.BuildConfig
import app.superbook.notes.update.ApkDownloadInstaller
import app.superbook.notes.update.GithubReleaseClient
import app.superbook.notes.update.UpdateCheckResult
import app.superbook.notes.update.UpdateHttp
import app.superbook.notes.ui.components.SettingsGroup
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
fun AppUpdateSection() {
    val context = LocalContext.current
    val activity = context as? Activity
    val scope = rememberCoroutineScope()
    val client = remember { GithubReleaseClient() }
    val installer = remember { ApkDownloadInstaller(context) }
    var checking by remember { mutableStateOf(false) }
    var downloading by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<String?>(null) }
    var available by remember { mutableStateOf<UpdateCheckResult.Available?>(null) }
    var queuedUpdate by remember { mutableStateOf<UpdateCheckResult.Available?>(null) }
    val downloadHandler = remember { mutableStateOf<(UpdateCheckResult.Available) -> Unit>({}) }

    val installPermission = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (installer.canInstallPackages()) {
            queuedUpdate?.let { downloadHandler.value(it) }
        }
    }

    fun runCheck() {
        scope.launch {
            checking = true
            status = null
            available = null
            val result = client.checkForUpdate()
            checking = false
            when (result) {
                is UpdateCheckResult.Available -> {
                    available = result
                    status = "发现新版本 ${result.versionName}"
                }
                UpdateCheckResult.UpToDate -> status = "当前已是最新版本（${BuildConfig.VERSION_NAME}）"
                UpdateCheckResult.NoPublishedRelease -> status = "暂无已发布的更新，应用已是最新"
                is UpdateCheckResult.Error -> status = result.message
            }
        }
    }

    fun startDownload(update: UpdateCheckResult.Available) {
        if (activity == null) {
            status = "无法启动安装"
            return
        }
        if (!installer.canInstallPackages()) {
            queuedUpdate = update
            installer.buildInstallPermissionIntent()?.let { installPermission.launch(it) }
            status = "请允许安装未知应用后再次点击「下载并安装」"
            return
        }
        queuedUpdate = null
        scope.launch {
            downloading = true
            status = "正在下载…"
            runCatching {
                val file = installer.downloadApk(update.apkUrl, update.versionName, update.apkApiUrl)
                installer.startInstall(activity, file)
                status = "已下载，请完成安装"
            }.onFailure {
                status = "下载失败：${UpdateHttp.userMessage(it)}"
            }
            downloading = false
        }
    }
    downloadHandler.value = ::startDownload

    SettingsGroup(title = "软件更新") {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                "当前版本 ${BuildConfig.VERSION_NAME}（${BuildConfig.VERSION_CODE}）",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (checking) {
                CircularProgressIndicator(modifier = Modifier.padding(vertical = 4.dp))
            }
            if (downloading) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
            status?.let {
                Text(it, style = MaterialTheme.typography.bodyMedium)
            }
            available?.let { update ->
                val sizeMb = (update.apkSizeBytes / (1024.0 * 1024.0) * 10).roundToInt() / 10.0
                Text(
                    "${update.displayTitle} · 约 ${sizeMb} MB",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (update.releaseNotes.isNotBlank()) {
                    Text(
                        update.releaseNotes.take(400),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Button(
                    onClick = { startDownload(update) },
                    enabled = !downloading,
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("下载并安装") }
            }
            OutlinedButton(
                onClick = { runCheck() },
                enabled = !checking && !downloading,
                modifier = Modifier.fillMaxWidth(),
            ) { Text(if (available == null) "检查更新" else "重新检查") }
        }
    }
}