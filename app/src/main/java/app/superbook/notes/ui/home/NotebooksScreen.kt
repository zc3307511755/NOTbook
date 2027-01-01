package app.superbook.notes.ui.home

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import app.superbook.notes.AppContainer
import app.superbook.notes.ui.components.BlackPlusButton
import app.superbook.notes.ui.components.EmptyStateMotion
import app.superbook.notes.ui.components.GlassSurface
import app.superbook.notes.export.PdfExporter
import app.superbook.notes.ui.components.SecondaryScaffold
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.launch
import java.io.File

@Composable
fun NotebooksScreen(
    container: AppContainer,
    onOpenNotebook: (String) -> Unit,
    createSignal: Int = 0,
) {
    val notebooks by container.repo.notebooks().collectAsState(initial = emptyList())
    var counts by remember { mutableStateOf<Map<String, Int>>(emptyMap()) }
    val scope = rememberCoroutineScope()
    androidx.compose.runtime.LaunchedEffect(notebooks) {
        counts = container.repo.allNotes()
            .filter { it.deletedAt == null && it.notebookUuid != null }
            .groupingBy { it.notebookUuid!! }
            .eachCount()
    }
    var creating by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    var unlockId by remember { mutableStateOf<String?>(null) }
    var password by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    androidx.compose.runtime.LaunchedEffect(createSignal) {
        if (createSignal > 0) creating = true
    }

    Column(Modifier.fillMaxSize()) {
        if (notebooks.isEmpty()) {
            EmptyStateMotion("还没有笔记本", "点右下角按钮新建一个。", Modifier.weight(1f))
        } else LazyColumn(contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.weight(1f)) {
            items(notebooks, key = { it.uuid }) { nb ->
                GlassSurface(
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        if (nb.encrypted && !container.session.isNotebookUnlocked(nb.uuid)) {
                            unlockId = nb.uuid
                            password = ""
                            error = null
                        } else onOpenNotebook(nb.uuid)
                    },
                ) {
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(nb.name, style = MaterialTheme.typography.titleMedium)
                            Text(
                                listOf(
                                    if (nb.encrypted) "已加密" else "本地笔记本",
                                    if (nb.encrypted && !container.session.isNotebookUnlocked(nb.uuid)) {
                                        "解锁后可见"
                                    } else {
                                        "${counts[nb.uuid] ?: 0} 条笔记"
                                    },
                                ).joinToString(" · "),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (nb.encrypted) Icon(Icons.Filled.Lock, contentDescription = "加密")
                    }
                }
            }
        }
    }

    if (creating) {
        AlertDialog(
            onDismissRequest = { creating = false },
            title = { Text("新建笔记本") },
            text = { OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("名称") }) },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        container.repo.createNotebook(name)
                        name = ""
                        creating = false
                    }
                }) { Text("创建") }
            },
            dismissButton = { TextButton(onClick = { creating = false }) { Text("取消") } },
        )
    }

    if (unlockId != null) {
        AlertDialog(
            onDismissRequest = { unlockId = null },
            title = { Text("解锁笔记本") },
            text = {
                Column {
                    OutlinedTextField(value = password, onValueChange = { password = it }, label = { Text("密码") }, visualTransformation = PasswordVisualTransformation())
                    if (error != null) Text(error!!, color = MaterialTheme.colorScheme.error)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        val ok = container.repo.unlockNotebook(unlockId!!, password.toCharArray())
                        if (ok) {
                            val id = unlockId!!
                            unlockId = null
                            onOpenNotebook(id)
                        } else error = "密码不正确"
                    }
                }) { Text("解锁") }
            },
            dismissButton = { TextButton(onClick = { unlockId = null }) { Text("取消") } },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalSharedTransitionApi::class)
@Composable
fun NotebookNotesScreen(
    container: AppContainer,
    notebookId: String,
    onBack: () -> Unit,
    onOpen: (String) -> Unit,
    onNew: () -> Unit,
    sharedTransitionScope: SharedTransitionScope? = null,
    animatedVisibilityScope: AnimatedVisibilityScope? = null,
) {
    val notes by container.repo.notesInNotebook(notebookId).collectAsState(initial = emptyList())
    var previews by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var todoProgress by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var reminders by remember { mutableStateOf(emptySet<String>()) }
    var selecting by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf(setOf<String>()) }
    var pendingDelete by remember { mutableStateOf<List<String>?>(null) }
    var moving by remember { mutableStateOf(false) }
    val snackbar = rememberNoteSnackbar()
    androidx.compose.runtime.LaunchedEffect(notes) {
        previews = notes.associate { note -> note.uuid to notePreview(container, note) }
        todoProgress = notes.mapNotNull { note -> noteTodoProgress(container, note)?.let { note.uuid to it } }.toMap()
        reminders = container.repo.enabledReminders().mapNotNull { it.noteUuid }.toSet()
    }
    val notebooks by container.repo.notebooks().collectAsState(initial = emptyList())
    val notebook = notebooks.firstOrNull { it.uuid == notebookId }
    val sessionRev by container.session.revision.collectAsState()
    val locked = sessionRev >= 0 && notebook?.encrypted == true && !container.session.isNotebookUnlocked(notebookId)
    val scope = rememberCoroutineScope()
    var unlockPassword by remember { mutableStateOf("") }
    var unlockError by remember { mutableStateOf<String?>(null) }
    var encryptDialog by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf(false) }
    var rename by remember { mutableStateOf("") }
    var encryptError by remember { mutableStateOf<String?>(null) }
    var password by remember { mutableStateOf("") }
    var pdfPreview by remember { mutableStateOf<String?>(null) }
    val context = LocalContext.current
    val pdfSaver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                val ids = notes.filter { it.deletedAt == null }.map { it.uuid }
                val tmp = File(container.files.exportDir, "notebook-$notebookId.pdf")
                PdfExporter.writeNotes(container, ids, tmp)
                context.contentResolver.openOutputStream(uri)?.use { out -> tmp.inputStream().use { it.copyTo(out) } }
                    ?: error("无法写入所选位置")
            }
        }
    }

    if (locked) {
        SecondaryScaffold(title = notebook?.name ?: "笔记本", onBack = onBack) { padding ->
            Column(Modifier.padding(padding).padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("这个笔记本已锁定")
                OutlinedTextField(
                    value = unlockPassword,
                    onValueChange = { unlockPassword = it; unlockError = null },
                    label = { Text("密码") },
                    visualTransformation = PasswordVisualTransformation(),
                )
                if (unlockError != null) Text(unlockError!!, color = MaterialTheme.colorScheme.error)
                Button(onClick = {
                    scope.launch {
                        val ok = container.repo.unlockNotebook(notebookId, unlockPassword.toCharArray())
                        if (!ok) unlockError = "密码不正确" else unlockPassword = ""
                    }
                }) { Text("解锁") }
            }
        }
    } else {
    SecondaryScaffold(
        title = notebook?.name ?: "笔记本",
        onBack = onBack,
        actions = {
            TextButton(onClick = {
                rename = notebook?.name.orEmpty()
                renaming = true
            }) { Text("重命名") }
            TextButton(onClick = { encryptError = null; encryptDialog = true }) { Text(if (notebook?.encrypted == true) "加密设置" else "加密") }
            TextButton(onClick = {
                scope.launch {
                    val ids = notes.filter { it.deletedAt == null }.map { it.uuid }
                    pdfPreview = PdfExporter.previewText(container, ids)
                }
            }) { Text("导出 PDF") }
            TextButton(onClick = { confirmDelete = true }) { Text("删除") }
        },
        floating = { BlackPlusButton(onClick = onNew, contentDescription = "新建笔记") },
    ) { padding ->
        val visible = notes.filter { it.deletedAt == null }
        Box(Modifier.padding(padding).fillMaxSize()) {
            Column(Modifier.fillMaxSize()) {
                if (selecting) {
                    MultiSelectBar(
                        count = selected.size,
                        onPin = {
                            scope.launch {
                                val chosen = visible.filter { it.uuid in selected }
                                val pin = chosen.any { it.pinnedAt == null }
                                chosen.forEach { container.repo.pin(it.uuid, pin) }
                                selecting = false
                                selected = emptySet()
                            }
                        },
                        onMove = { moving = true },
                        onDelete = { pendingDelete = selected.toList() },
                        onCancel = {
                            selecting = false
                            selected = emptySet()
                        },
                    )
                }
                if (visible.isEmpty()) {
                    EmptyStateMotion(
                        "这个笔记本还没有笔记",
                        "点右下角开始写。",
                        Modifier.fillMaxSize(),
                    )
                } else {
                    LazyColumn(contentPadding = PaddingValues(horizontal = 18.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(visible, key = { it.uuid }) { note ->
                            SwipeNoteRow(
                                note = note,
                                selecting = selecting,
                                onSwipeDelete = { pendingDelete = listOf(note.uuid) },
                            ) {
                                NoteCard(
                                    note = note,
                                    notebookName = notebook?.name,
                                    title = container.repo.displayTitle(note),
                                    onOpen = { id ->
                                        if (selecting) {
                                            selected = if (id in selected) selected - id else selected + id
                                        } else {
                                            onOpen(id)
                                        }
                                    },
                                    snippet = previews[note.uuid],
                                    container = container,
                                    hasReminder = note.uuid in reminders,
                                    todoProgress = todoProgress[note.uuid],
                                    selected = note.uuid in selected,
                                    selecting = selecting,
                                    onLongPress = {
                                        selecting = true
                                        selected = selected + note.uuid
                                    },
                                    sharedTransitionScope = sharedTransitionScope,
                                    animatedVisibilityScope = animatedVisibilityScope,
                                )
                            }
                        }
                    }
                }
            }
            NoteSnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp))
        }
    }
    val deleting = pendingDelete
    if (deleting != null) {
        TrashConfirmDialog(
            count = deleting.size,
            onConfirm = {
                pendingDelete = null
                selecting = false
                selected = emptySet()
                scope.launch { trashWithUndo(container, deleting, snackbar) }
            },
            onDismiss = { pendingDelete = null },
        )
    }
    if (moving) {
        MoveNotebookDialog(
            notebooks = notebooks,
            container = container,
            onPick = { target ->
                moving = false
                scope.launch {
                    selected.forEach { container.repo.moveToNotebook(it, target) }
                    selecting = false
                    selected = emptySet()
                }
            },
            onDismiss = { moving = false },
        )
    }

    if (encryptDialog) {
        AlertDialog(
            onDismissRequest = { encryptDialog = false },
            title = { Text(if (notebook?.encrypted == true) "解除加密" else "加密笔记本") },
            text = {
                Column {
                    Text(
                        if (notebook?.encrypted == true) {
                            "解除加密后，这些笔记会恢复为普通本地笔记。请输入当前笔记本密码。如果忘记密码，无法找回，也无法解除加密。"
                        } else {
                            "加密后，未解锁时这些笔记不会出现在时间线和搜索中。新密码至少 6 位。如果忘记笔记本密码，无法找回。"
                        },
                    )
                    OutlinedTextField(value = password, onValueChange = { password = it; encryptError = null }, label = { Text("密码") }, visualTransformation = PasswordVisualTransformation())
                    if (encryptError != null) Text(encryptError!!, color = MaterialTheme.colorScheme.error)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val removing = notebook?.encrypted == true
                    if (removing && password.length < 4) {
                        encryptError = "请输入当前笔记本密码"
                        return@TextButton
                    }
                    if (!removing && password.length < 6) {
                        encryptError = "新密码至少 6 位"
                        return@TextButton
                    }
                    scope.launch {
                        val ok = runCatching {
                            if (notebook?.encrypted == true) {
                                container.repo.removeNotebookEncryption(notebookId, password.toCharArray())
                            } else {
                                container.repo.encryptNotebook(notebookId, password.toCharArray())
                                true
                            }
                        }.getOrElse {
                            encryptError = it.message ?: "加密失败"
                            false
                        }
                        if (ok) {
                            password = ""
                            encryptDialog = false
                        } else if (encryptError == null) {
                            encryptError = "密码不正确"
                        }
                    }
                }) { Text(if (notebook?.encrypted == true) "解除加密" else "加密") }
            },
            dismissButton = { TextButton(onClick = { encryptDialog = false }) { Text("取消") } },
        )
    }
    if (renaming) {
        AlertDialog(
            onDismissRequest = { renaming = false },
            title = { Text("重命名笔记本") },
            text = { OutlinedTextField(value = rename, onValueChange = { rename = it }, label = { Text("名称") }) },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        container.repo.renameNotebook(notebookId, rename)
                        renaming = false
                    }
                }) { Text("保存") }
            },
            dismissButton = { TextButton(onClick = { renaming = false }) { Text("取消") } },
        )
    }
    if (pdfPreview != null) {
        AlertDialog(
            onDismissRequest = { pdfPreview = null },
            title = { Text("导出笔记本 PDF") },
            text = { androidx.compose.material3.Text(pdfPreview!!) },
            confirmButton = {
                TextButton(onClick = {
                    pdfPreview = null
                    pdfSaver.launch("superbook-notebook.pdf")
                }) { Text("选择保存位置") }
            },
            dismissButton = { TextButton(onClick = { pdfPreview = null }) { Text("取消") } },
        )
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("删除笔记本") },
            text = { Text("其中的笔记会移到回收站，提醒会取消。") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    scope.launch {
                        container.deleteNotebook(notebookId)
                        onBack()
                    }
                }) { Text("删除") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("取消") } },
        )
    }
    }
}
