package app.superbook.notes.ui.migration

import android.Manifest
import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.Row
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import app.superbook.notes.AppContainer
import app.superbook.notes.backup.ConflictChoice
import app.superbook.notes.migration.MigrationClient
import app.superbook.notes.migration.MigrationOffer
import app.superbook.notes.migration.MigrationServer
import app.superbook.notes.migration.MigrationWork
import app.superbook.notes.ui.qr.QrBitmaps
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import android.os.Handler
import android.os.Looper
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MigrationScreen(container: AppContainer, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var status by remember { mutableStateOf("两台手机需连接同一 Wi-Fi，或由接收方开启热点。") }
    var password by remember { mutableStateOf("") }
    var qr by remember { mutableStateOf<Bitmap?>(null) }
    var offerText by remember { mutableStateOf("") }
    var manual by remember { mutableStateOf("") }
    var server by remember { mutableStateOf<MigrationServer?>(null) }
    var scanning by remember { mutableStateOf(false) }
    var overwriteLocal by remember { mutableStateOf(false) }
    var confirmOverwrite by remember { mutableStateOf(false) }
    val overwriteNow = rememberUpdatedState(overwriteLocal)
    val json = remember { Json { ignoreUnknownKeys = true } }
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    fun postStatus(text: String) {
        mainHandler.post { status = text }
    }
    val cameraPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        scanning = granted
        if (!granted) status = "需要相机权限才能扫码，也可粘贴或手动连接。"
    }

    fun startReceive() {
        server?.stop()
        val restorePassword = password
        val s = MigrationServer(
            onPayload = { bytes ->
                MigrationWork.start(context)
                app.superbook.notes.domain.ExclusiveDataOps.beginRestoreOrMigrate()
                try {
                    val overwrite = overwriteNow.value
                    val result = container.backup.restore(
                        restorePassword.toCharArray(),
                        bytes,
                        emptyMap(),
                        defaultChoice = if (overwrite) ConflictChoice.OVERWRITE else ConflictChoice.KEEP_LOCAL,
                        preserveExistingAuxiliary = !overwrite,
                    )
                    container.scheduler.rescheduleAll()
                    container.refreshWidgets()
                    val signature = java.io.File(container.files.signatures, "custom.png")
                    if (signature.exists()) container.settings.setSignaturePath(signature.absolutePath)
                    val extra = result.summarySuffix()
                    postStatus(if (extra.isNotBlank()) "迁移完成$extra" else "迁移完成")
                } finally {
                    app.superbook.notes.domain.ExclusiveDataOps.endRestoreOrMigrate()
                    MigrationWork.stop(context)
                }
            },
            onStatus = { postStatus(it) },
        )
        val offer = s.start()
        server = s
        val text = json.encodeToString(offer)
        offerText = text
        qr = QrBitmaps.encode(text)
        status = "请让旧手机扫码。配对码 ${offer.pin}，地址 ${offer.host}:${offer.port}"
    }

    DisposableEffect(Unit) {
        onDispose { server?.stop() }
    }

    app.superbook.notes.ui.components.SecondaryScaffold(title = "局域网迁移", onBack = onBack) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).padding(16.dp).verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedTextField(
                password,
                { password = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("迁移密码（用于加密备份包）") },
                visualTransformation = PasswordVisualTransformation(),
            )
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text("覆盖本机已有笔记和附件", modifier = Modifier.weight(1f).padding(end = 12.dp))
                Switch(checked = overwriteLocal, onCheckedChange = { overwriteLocal = it })
            }
            Text(
                if (overwriteLocal) {
                    "已选择覆盖。迁移会用旧手机的同名笔记替换本机笔记和附件。"
                } else {
                    "默认保留本机已有的笔记和附件，只补上旧手机多出来的内容。"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Button(
                onClick = {
                    if (overwriteLocal) {
                        confirmOverwrite = true
                    } else {
                        startReceive()
                    }
                },
                enabled = password.length >= 4,
                modifier = Modifier.fillMaxWidth(),
            ) { Text("我是新手机，显示二维码") }
            qr?.let { Image(it.asImageBitmap(), contentDescription = "迁移二维码", modifier = Modifier.size(240.dp)) }
            if (offerText.isNotBlank()) Text(offerText, style = MaterialTheme.typography.bodySmall)
            Button(
                onClick = { cameraPermission.launch(Manifest.permission.CAMERA) },
                enabled = password.length >= 4,
                modifier = Modifier.fillMaxWidth(),
            ) { Text(if (scanning) "正在扫码…" else "我是旧手机，打开相机扫码") }
            if (scanning) {
                QrScanPreview(
                    onQr = { raw ->
                        manual = raw
                        scanning = false
                        status = "已识别二维码，确认后发送数据。"
                    },
                )
                TextButton(onClick = { scanning = false }) { Text("关闭相机") }
            }
            OutlinedTextField(manual, { manual = it }, modifier = Modifier.fillMaxWidth(), label = { Text("扫码失败时粘贴二维码内容或 host:port:pin:pub") })
            Button(
                onClick = {
                    scope.launch {
                        MigrationWork.start(context)
                        app.superbook.notes.domain.ExclusiveDataOps.beginRestoreOrMigrate()
                        runCatching {
                            val offer = parseOffer(manual.ifBlank { offerText }, json)
                            val blob = withContext(Dispatchers.IO) {
                                container.backup.exportPlainPayloadForMigration(password.toCharArray())
                            }
                            withContext(Dispatchers.IO) {
                                MigrationClient().send(offer, blob, password.toCharArray()) { postStatus(it) }
                            }
                        }.onFailure { status = it.message ?: "发送失败" }
                        app.superbook.notes.domain.ExclusiveDataOps.endRestoreOrMigrate()
                        MigrationWork.stop(context)
                    }
                },
                enabled = password.length >= 4,
                modifier = Modifier.fillMaxWidth(),
            ) { Text("我是旧手机，发送数据") }
            Text(status, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("传输使用椭圆曲线密钥交换，备份内容全程加密。", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    if (confirmOverwrite) {
        AlertDialog(
            onDismissRequest = { confirmOverwrite = false },
            title = { Text("覆盖本机笔记") },
            text = { Text("迁移会用旧手机的同名笔记替换本机笔记和附件。本机多出来的内容仍会保留。") },
            confirmButton = {
                TextButton(onClick = {
                    confirmOverwrite = false
                    startReceive()
                }) { Text("覆盖并显示二维码") }
            },
            dismissButton = { TextButton(onClick = { confirmOverwrite = false }) { Text("取消") } },
        )
    }
}

private fun parseOffer(raw: String, json: Json): MigrationOffer {
    val text = raw.trim()
    if (text.startsWith("{")) return json.decodeFromString(text)
    val parts = text.split(":")
    require(parts.size >= 4) { "无法解析连接信息" }
    return MigrationOffer(host = parts[0], port = parts[1].toInt(), pin = parts[2], pub = parts.drop(3).joinToString(":"))
}
