package app.superbook.notes.ui.backup

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import android.content.Intent
import androidx.compose.runtime.collectAsState
import app.superbook.notes.AppContainer
import app.superbook.notes.backup.AutoBackupRunner
import app.superbook.notes.backup.AutoBackupScheduler
import app.superbook.notes.backup.AutoBackupSecretStore
import app.superbook.notes.backup.BackupPreview
import app.superbook.notes.backup.BackupWork
import app.superbook.notes.backup.ConflictChoice
import app.superbook.notes.data.prefs.AppSettings
import app.superbook.notes.domain.AutoBackupFrequency
import app.superbook.notes.domain.AutoBackupSchedule
import app.superbook.notes.domain.ExclusiveDataOps
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BackupScreen(container: AppContainer, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var password by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("备份会加密保存，附件不会以明文出现在备份文件中。") }
    var preview by remember { mutableStateOf<BackupPreview?>(null) }
    var pendingBlob by remember { mutableStateOf<ByteArray?>(null) }
    var confirmRestore by remember { mutableStateOf<Map<String, ConflictChoice>?>(null) }
    var choices by remember { mutableStateOf<Map<String, ConflictChoice>>(emptyMap()) }
    var notebookPasswords by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var conflictTitles by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    androidx.compose.runtime.LaunchedEffect(preview) {
        val conflicts = preview?.conflicts.orEmpty()
        conflictTitles = conflicts.associate { conflict ->
            val note = container.repo.getNote(conflict.uuid)
            conflict.uuid to (note?.let { container.repo.displayTitle(it) } ?: conflict.title)
        }
    }
    val createDoc = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val tmp = File(context.cacheDir, "superbook-export.sbk")
            BackupWork.start(context)
            runCatching {
                withContext(Dispatchers.IO) {
                    container.backup.createBackup(password.toCharArray(), tmp)
                    val blob = tmp.readBytes()
                    val checked = container.backup.verify(password.toCharArray(), blob)
                    require(checked.ok) { checked.message.ifBlank { "备份校验失败，没有记为成功" } }
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        blob.inputStream().use { it.copyTo(out) }
                    } ?: error("无法写入所选位置")
                }
                container.settings.recordSuccessfulBackup()
                status = "备份已保存到你选择的位置"
            }.onFailure { status = it.message ?: "备份失败" }
            tmp.delete()
            BackupWork.stop(context)
        }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                val blob = withContext(Dispatchers.IO) {
                    container.files.readUriCapped(uri, app.superbook.notes.domain.Limits.MAX_BACKUP_BYTES)
                }
                pendingBlob = blob
                val checked = withContext(Dispatchers.IO) {
                    container.backup.verify(password.toCharArray(), blob)
                }
                require(checked.ok) { checked.message }
                val next = withContext(Dispatchers.IO) {
                    container.backup.preview(password.toCharArray(), blob, container.repo.allNotes())
                }
                preview = next
                choices = next.conflicts.associate { conflict ->
                    conflict.uuid to ConflictChoice.KEEP_LOCAL
                }
                status = "已读取备份。冲突的笔记可以逐条选择。"
            }.onFailure { status = it.message ?: "无法读取备份" }
        }
    }

    app.superbook.notes.ui.components.SecondaryScaffold(title = "本地备份", onBack = onBack) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).padding(16.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("备份密码") },
                visualTransformation = PasswordVisualTransformation(),
            )
            Button(
                onClick = {
                    val name = "superbook-" + SimpleDateFormat("yyyyMMdd-HHmmss", Locale.CHINA).format(Date()) + ".sbk"
                    createDoc.launch(name)
                },
                enabled = password.length >= 4,
                modifier = Modifier.fillMaxWidth(),
            ) { Text("创建加密备份") }
            Text(
                "恢复前会检查备份头、附件数量、校验值和加密认证。密码错误或文件损坏时，不会改动本机笔记。默认冲突策略是保留本地。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                "会打开系统文件选择器，把备份保存到你指定的位置。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Button(onClick = { picker.launch("*/*") }, enabled = password.length >= 4, modifier = Modifier.fillMaxWidth()) {
                Text("选择备份并预览")
            }
            preview?.let { p ->
                Text("备份时间：${SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.CHINA).format(Date(p.createdAt))}")
                Text("笔记 ${p.noteCount} · 笔记本 ${p.notebookCount} · 附件 ${p.attachmentCount}")
                Text("提醒 ${p.reminderCount} · 倒数日 ${p.countdownCount}")
                if (p.conflicts.isEmpty()) Text("没有冲突，恢复会补上备份里多出来的内容。")
                p.conflicts.forEach { c ->
                    val selected = choices[c.uuid] ?: ConflictChoice.KEEP_LOCAL
                    Text(conflictTitles[c.uuid] ?: c.title, style = MaterialTheme.typography.titleSmall)
                    Text(
                        "本地 ${formatBackupTime(c.localUpdatedAt)} · 备份 ${formatBackupTime(c.backupUpdatedAt)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(
                            selected = selected == ConflictChoice.KEEP_LOCAL,
                            onClick = { choices = choices + (c.uuid to ConflictChoice.KEEP_LOCAL) },
                            label = { Text("保留本地") },
                        )
                        FilterChip(
                            selected = selected == ConflictChoice.OVERWRITE,
                            onClick = { choices = choices + (c.uuid to ConflictChoice.OVERWRITE) },
                            label = { Text("用备份") },
                        )
                        FilterChip(
                            selected = selected == ConflictChoice.IMPORT_COPY,
                            onClick = { choices = choices + (c.uuid to ConflictChoice.IMPORT_COPY) },
                            label = { Text("存副本") },
                        )
                    }
                    val notebookId = c.notebookUuid
                    if (selected == ConflictChoice.IMPORT_COPY && c.encrypted && notebookId != null &&
                        !container.session.isNotebookUnlocked(notebookId)
                    ) {
                        OutlinedTextField(
                            value = notebookPasswords[notebookId].orEmpty(),
                            onValueChange = { notebookPasswords = notebookPasswords + (notebookId to it) },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("${c.notebookName ?: "笔记本"}密码") },
                            visualTransformation = PasswordVisualTransformation(),
                        )
                    }
                }
                Button(
                    onClick = { confirmRestore = p.conflicts.associate { it.uuid to (choices[it.uuid] ?: ConflictChoice.KEEP_LOCAL) } },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("按每条笔记的选择恢复") }
            }
            Text(status, color = MaterialTheme.colorScheme.onSurfaceVariant)
            AutoBackupSection(container)
        }
    }
    val choice = confirmRestore
    if (choice != null) {
        val keep = choice.values.count { it == ConflictChoice.KEEP_LOCAL }
        val overwrite = choice.values.count { it == ConflictChoice.OVERWRITE }
        val copy = choice.values.count { it == ConflictChoice.IMPORT_COPY }
        val label = "保留本地 $keep 条，用备份覆盖 $overwrite 条，另存副本 $copy 条。副本会带上自己的附件。"
        AlertDialog(
            onDismissRequest = { confirmRestore = null },
            title = { Text("恢复备份") },
            text = { Text(label) },
            confirmButton = {
                TextButton(onClick = {
                    val selected = choice
                    confirmRestore = null
                    scope.launch {
                        val blob = pendingBlob ?: return@launch
                        val done = "恢复完成：保留本地 $keep 条，覆盖 $overwrite 条，副本 $copy 条"
                        val passwords = notebookPasswords.mapValues { it.value.toCharArray() }
                        BackupWork.start(context)
                        ExclusiveDataOps.beginRestoreOrMigrate()
                        runCatching {
                            val result = withContext(Dispatchers.IO) {
                                container.backup.restore(
                                    password.toCharArray(),
                                    blob,
                                    selected,
                                    notebookPasswords = passwords,
                                )
                            }
                            container.scheduler.rescheduleAll()
                            container.refreshWidgets()
                            val signature = File(container.files.signatures, "custom.png")
                            if (signature.exists()) container.settings.setSignaturePath(signature.absolutePath)
                            status = done + result.summarySuffix()
                        }.onFailure { status = it.message ?: "恢复失败" }
                        ExclusiveDataOps.endRestoreOrMigrate()
                        BackupWork.stop(context)
                    }
                }) { Text("开始恢复") }
            },
            dismissButton = { TextButton(onClick = { confirmRestore = null }) { Text("取消") } },
        )
    }
}

@Composable
private fun AutoBackupSection(container: AppContainer) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings by container.settings.settings.collectAsState(initial = AppSettings())
    val secrets = remember { AutoBackupSecretStore(context) }
    var passphrase by remember { mutableStateOf("") }
    var confirmPass by remember { mutableStateOf("") }
    var explain by remember { mutableStateOf(false) }
    var pendingFrequency by remember { mutableStateOf(AutoBackupFrequency.OFF) }
    var autoStatus by remember { mutableStateOf("") }
    val frequency = AutoBackupFrequency.fromStored(settings.autoBackupFrequency)
    val shownOn = AutoBackupSchedule.canShowAsOn(
        settings.autoBackupFolderUri,
        secrets.hasWrappedSecret(),
        frequency,
    )
    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        runCatching { context.contentResolver.takePersistableUriPermission(uri, flags) }
        scope.launch {
            container.settings.setAutoBackupFolderUri(uri.toString())
            AutoBackupScheduler.rearm(context)
            autoStatus = "已选择自动备份文件夹"
        }
    }
    Text("自动加密备份", style = MaterialTheme.typography.titleMedium)
    Text(
        "默认关闭。开启前需要选择文件夹并设置恢复口令。自动备份使用与手动备份相同的加密 .sbk 格式，另一台设备可用同一恢复口令还原。口令只以系统密钥库封装后的密文保存在本机，不会写入明文偏好、日志或数据库。",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Text(
        if (shownOn) "自动备份已开启：${frequency.label}" else "自动备份未开启",
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Text(
        if (settings.autoBackupFolderUri.isNullOrBlank()) "还没有选择文件夹" else "已选择备份文件夹",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Button(onClick = { folderPicker.launch(null) }, modifier = Modifier.fillMaxWidth()) {
        Text("选择自动备份文件夹")
    }
    OutlinedTextField(
        value = passphrase,
        onValueChange = { passphrase = it },
        modifier = Modifier.fillMaxWidth(),
        label = { Text("恢复口令") },
        visualTransformation = PasswordVisualTransformation(),
    )
    OutlinedTextField(
        value = confirmPass,
        onValueChange = { confirmPass = it },
        modifier = Modifier.fillMaxWidth(),
        label = { Text("再次输入恢复口令") },
        visualTransformation = PasswordVisualTransformation(),
    )
    Button(
        onClick = {
            if (passphrase.length < 4) {
                autoStatus = "恢复口令至少 4 位"
                return@Button
            }
            if (passphrase != confirmPass) {
                autoStatus = "两次输入的恢复口令不一致"
                return@Button
            }
            val chars = passphrase.toCharArray()
            val ok = secrets.wrapAndStore(chars)
            chars.fill('\u0000')
            passphrase = ""
            confirmPass = ""
            autoStatus = if (ok) "恢复口令已用系统密钥库封装保存" else "无法使用系统密钥库，自动备份未开启"
            AutoBackupScheduler.rearm(context)
        },
        enabled = passphrase.length >= 4,
        modifier = Modifier.fillMaxWidth(),
    ) { Text("保存恢复口令") }
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        AutoBackupFrequency.entries.forEach { item ->
            FilterChip(
                selected = frequency == item,
                onClick = {
                    if (item == AutoBackupFrequency.OFF) {
                        scope.launch {
                            container.settings.setAutoBackupFrequency(AutoBackupFrequency.OFF.stored)
                            AutoBackupScheduler.rearm(context)
                            autoStatus = "自动备份已关闭"
                        }
                    } else if (!settings.autoBackupExplained) {
                        pendingFrequency = item
                        explain = true
                    } else {
                        scope.launch {
                            if (settings.autoBackupFolderUri.isNullOrBlank() || !secrets.hasWrappedSecret()) {
                                autoStatus = "请先选择文件夹并保存恢复口令"
                                return@launch
                            }
                            container.settings.setAutoBackupFrequency(item.stored)
                            AutoBackupScheduler.rearm(context)
                            autoStatus = "自动备份已设为${item.label}"
                        }
                    }
                },
                label = { Text(item.label) },
            )
        }
    }
    Button(
        onClick = {
            scope.launch {
                autoStatus = "正在自动备份…"
                val result = withContext(Dispatchers.IO) { AutoBackupRunner.run(context, force = true) }
                autoStatus = result.message
            }
        },
        enabled = !settings.autoBackupFolderUri.isNullOrBlank() && secrets.hasWrappedSecret(),
        modifier = Modifier.fillMaxWidth(),
    ) { Text("立即备份一次") }
    if (autoStatus.isNotBlank()) {
        Text(autoStatus, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    if (explain) {
        AlertDialog(
            onDismissRequest = { explain = false },
            title = { Text("开启自动备份") },
            text = {
                Text("备份会保存到你选择的文件夹，并使用恢复口令加密。请记住恢复口令：如果丢失，这份备份将无法还原。Superbook 不会把口令存成明文。")
            },
            confirmButton = {
                TextButton(onClick = {
                    explain = false
                    scope.launch {
                        container.settings.setAutoBackupExplained()
                        if (settings.autoBackupFolderUri.isNullOrBlank() || !secrets.hasWrappedSecret()) {
                            autoStatus = "请先选择文件夹并保存恢复口令"
                            return@launch
                        }
                        container.settings.setAutoBackupFrequency(pendingFrequency.stored)
                        AutoBackupScheduler.rearm(context)
                        autoStatus = "自动备份已设为${pendingFrequency.label}"
                    }
                }) { Text("我已了解并开启") }
            },
            dismissButton = { TextButton(onClick = { explain = false }) { Text("取消") } },
        )
    }
}

private fun formatBackupTime(millis: Long): String =
    SimpleDateFormat("M月d日 HH:mm", Locale.CHINA).format(Date(millis))
