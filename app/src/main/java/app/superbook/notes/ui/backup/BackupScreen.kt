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
import app.superbook.notes.AppContainer
import app.superbook.notes.backup.BackupPreview
import app.superbook.notes.backup.BackupWork
import app.superbook.notes.backup.ConflictChoice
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
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        tmp.inputStream().use { it.copyTo(out) }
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
                        BackupWork.stop(context)
                    }
                }) { Text("开始恢复") }
            },
            dismissButton = { TextButton(onClick = { confirmRestore = null }) { Text("取消") } },
        )
    }
}

private fun formatBackupTime(millis: Long): String =
    SimpleDateFormat("M月d日 HH:mm", Locale.CHINA).format(Date(millis))
