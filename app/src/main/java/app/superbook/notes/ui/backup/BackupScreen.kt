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
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                val blob = context.contentResolver.openInputStream(uri)!!.use { it.readBytes() }
                pendingBlob = blob
                preview = container.backup.preview(password.toCharArray(), blob, container.repo.allNotes())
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
                    scope.launch {
                        runCatching {
                            val name = "superbook-" + SimpleDateFormat("yyyyMMdd-HHmmss", Locale.CHINA).format(Date()) + ".sbk"
                            val dest = File(container.files.backupDir, name)
                            withContext(Dispatchers.IO) { container.backup.createBackup(password.toCharArray(), dest) }
                            status = "已保存到应用目录：${dest.name}"
                        }.onFailure { status = it.message ?: "备份失败" }
                    }
                },
                enabled = password.length >= 4,
                modifier = Modifier.fillMaxWidth(),
            ) { Text("创建加密备份") }
            Button(onClick = { picker.launch("*/*") }, enabled = password.length >= 4, modifier = Modifier.fillMaxWidth()) {
                Text("选择备份并预览")
            }
            preview?.let { p ->
                Text("备份时间：${SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.CHINA).format(Date(p.createdAt))}")
                Text("笔记 ${p.noteCount} · 笔记本 ${p.notebookCount} · 附件 ${p.attachmentCount}")
                Text("提醒 ${p.reminderCount} · 倒数日 ${p.countdownCount}")
                if (p.conflicts.isEmpty()) Text("没有冲突")
                p.conflicts.forEach { c ->
                    Text("冲突：${c.title}（本地 ${c.localUpdatedAt} / 备份 ${c.backupUpdatedAt}）", style = MaterialTheme.typography.bodySmall)
                }
                Button(
                    onClick = {
                        scope.launch {
                            val blob = pendingBlob ?: return@launch
                            val choices = p.conflicts.associate { it.uuid to ConflictChoice.OVERWRITE }
                            runCatching {
                                container.backup.restore(password.toCharArray(), blob, choices)
                                container.scheduler.rescheduleAll()
                                status = "恢复完成"
                            }.onFailure { status = it.message ?: "恢复失败" }
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("覆盖冲突并恢复") }
                Button(
                    onClick = {
                        scope.launch {
                            val blob = pendingBlob ?: return@launch
                            val choices = p.conflicts.associate { it.uuid to ConflictChoice.KEEP_LOCAL }
                            runCatching {
                                container.backup.restore(password.toCharArray(), blob, choices)
                                status = "已恢复，冲突项保留本地"
                            }.onFailure { status = it.message ?: "恢复失败" }
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("冲突时保留本地") }
                Button(
                    onClick = {
                        scope.launch {
                            val blob = pendingBlob ?: return@launch
                            val choices = p.conflicts.associate { it.uuid to ConflictChoice.IMPORT_COPY }
                            runCatching {
                                container.backup.restore(password.toCharArray(), blob, choices)
                                status = "冲突项已作为副本导入"
                            }.onFailure { status = it.message ?: "恢复失败" }
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("冲突时导入为副本") }
            }
            Text(status, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
