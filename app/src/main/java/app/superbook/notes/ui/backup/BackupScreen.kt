package app.superbook.notes.ui.backup

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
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
    val createDoc = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                val tmp = File(context.cacheDir, "superbook-export.sbk")
                withContext(Dispatchers.IO) {
                    container.backup.createBackup(password.toCharArray(), tmp)
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        tmp.inputStream().use { it.copyTo(out) }
                    } ?: error("无法写入所选位置")
                }
                tmp.delete()
                status = "备份已保存到你选择的位置"
            }.onFailure { status = it.message ?: "备份失败" }
        }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                val blob = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)!!.use { it.readBytes() }
                }
                pendingBlob = blob
                preview = withContext(Dispatchers.IO) {
                    container.backup.preview(password.toCharArray(), blob, container.repo.allNotes())
                }
                status = "已读取备份，请确认后恢复。"
            }.onFailure { status = it.message ?: "无法读取备份" }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(title = { Text("本地备份") }, navigationIcon = { TextButton(onClick = onBack) { Text("返回") } })
        }
    ) { padding ->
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
                if (p.conflicts.isEmpty()) Text("没有冲突")
                p.conflicts.forEach { c ->
                    Text(
                        "冲突：${c.title}（本地 ${formatBackupTime(c.localUpdatedAt)} / 备份 ${formatBackupTime(c.backupUpdatedAt)}）",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                Button(
                    onClick = { confirmRestore = p.conflicts.associate { it.uuid to ConflictChoice.OVERWRITE } },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("覆盖冲突并恢复") }
                Button(
                    onClick = { confirmRestore = p.conflicts.associate { it.uuid to ConflictChoice.KEEP_LOCAL } },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("冲突时保留本地") }
                Button(
                    onClick = { confirmRestore = p.conflicts.associate { it.uuid to ConflictChoice.IMPORT_COPY } },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("冲突时导入为副本") }
            }
            Text(status, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    val choice = confirmRestore
    if (choice != null) {
        val label = when (choice.values.firstOrNull()) {
            ConflictChoice.KEEP_LOCAL -> "冲突的笔记会保留手机上的版本。"
            ConflictChoice.IMPORT_COPY -> "冲突的笔记会额外导入一份。加密笔记的附件仍指向原来的那份。"
            else -> "冲突的笔记会被备份覆盖。"
        }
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
                        val done = when (selected.values.firstOrNull()) {
                            ConflictChoice.KEEP_LOCAL -> "已恢复，冲突项保留本地"
                            ConflictChoice.IMPORT_COPY -> "冲突项已作为副本导入"
                            else -> "恢复完成"
                        }
                        runCatching {
                            withContext(Dispatchers.IO) {
                                container.backup.restore(password.toCharArray(), blob, selected)
                            }
                            container.scheduler.rescheduleAll()
                            status = done
                        }.onFailure { status = it.message ?: "恢复失败" }
                    }
                }) { Text("开始恢复") }
            },
            dismissButton = { TextButton(onClick = { confirmRestore = null }) { Text("取消") } },
        )
    }
}

private fun formatBackupTime(millis: Long): String =
    SimpleDateFormat("M月d日 HH:mm", Locale.CHINA).format(Date(millis))
