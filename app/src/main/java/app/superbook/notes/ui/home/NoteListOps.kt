package app.superbook.notes.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.superbook.notes.AppContainer
import app.superbook.notes.data.db.NoteEntity
import app.superbook.notes.data.db.NotebookEntity
import app.superbook.notes.domain.BatchArchive
import app.superbook.notes.domain.BatchFavorite
import app.superbook.notes.domain.BatchTag
import app.superbook.notes.domain.NoteMerge
import app.superbook.notes.domain.SelectedNotesMarkdownExport
import app.superbook.notes.domain.TagNames
import app.superbook.notes.export.MarkdownExporter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SwipeNoteRow(
    note: NoteEntity,
    selecting: Boolean,
    onSwipeDelete: () -> Unit,
    content: @Composable () -> Unit,
) {
    val dismissState = rememberSwipeToDismissBoxState()
    val scope = rememberCoroutineScope()
    SwipeToDismissBox(
        state = dismissState,
        enableDismissFromStartToEnd = false,
        enableDismissFromEndToStart = !selecting,
        gesturesEnabled = !selecting,
        backgroundContent = {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color(0xFFB3261E), RoundedCornerShape(22.dp))
                    .padding(horizontal = 20.dp),
                contentAlignment = Alignment.CenterEnd,
            ) {
                Text("删除", color = Color.White)
            }
        },
        onDismiss = { direction ->
            if (direction == SwipeToDismissBoxValue.EndToStart) {
                onSwipeDelete()
                scope.launch { dismissState.reset() }
            }
        },
    ) {
        content()
    }
}

@Composable
fun MultiSelectBar(
    count: Int,
    onPin: () -> Unit,
    onFavorite: () -> Unit,
    onTag: () -> Unit,
    onMove: () -> Unit,
    onArchive: () -> Unit,
    onMerge: () -> Unit,
    onExport: () -> Unit,
    onDelete: () -> Unit,
    onCancel: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text("已选 $count 条", style = MaterialTheme.typography.titleSmall)
        Row(Modifier.horizontalScroll(rememberScrollState())) {
            TextButton(onClick = onPin, enabled = count > 0) { Text("置顶") }
            TextButton(onClick = onFavorite, enabled = count > 0) { Text(BatchFavorite.ACTION) }
            TextButton(onClick = onTag, enabled = count > 0) { Text(BatchTag.ACTION) }
            TextButton(onClick = onMove, enabled = count > 0) { Text("移动") }
            TextButton(onClick = onArchive, enabled = count > 0) { Text(BatchArchive.ACTION) }
            TextButton(onClick = onMerge, enabled = count > 0) { Text(app.superbook.notes.domain.NoteMerge.ACTION) }
            TextButton(onClick = onExport, enabled = count > 0) { Text(SelectedNotesMarkdownExport.ACTION) }
            TextButton(onClick = onDelete, enabled = count > 0) { Text("删除") }
            TextButton(onClick = onCancel) { Text("取消") }
        }
    }
}

@Composable
fun TrashConfirmDialog(
    count: Int,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (count > 1) "删除 $count 条笔记" else "删除笔记") },
        text = { Text("笔记会移到回收站，提醒会先停掉。") },
        confirmButton = { TextButton(onClick = onConfirm) { Text("删除") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

@Composable
fun ArchiveConfirmDialog(
    count: Int,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(BatchArchive.confirmTitle(count)) },
        text = { Text(BatchArchive.CONFIRM_BODY) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(BatchArchive.CONFIRM) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

@Composable
fun MoveNotebookDialog(
    notebooks: List<NotebookEntity>,
    container: AppContainer,
    onPick: (String?) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("移动到笔记本") },
        text = {
            androidx.compose.foundation.layout.Column {
                TextButton(onClick = { onPick(null) }) { Text("未分类") }
                notebooks.filter { it.deletedAt == null }.forEach { notebook ->
                    val locked = notebook.encrypted && !container.session.isNotebookUnlocked(notebook.uuid)
                    TextButton(
                        onClick = { if (!locked) onPick(notebook.uuid) },
                        enabled = !locked,
                    ) {
                        Text(if (locked) "${notebook.name}（未解锁）" else notebook.name)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

suspend fun trashWithUndo(
    container: AppContainer,
    ids: List<String>,
    snackbar: SnackbarHostState,
) {
    ids.forEach { container.trashNote(it) }
    val result = snackbar.showSnackbar(
        message = if (ids.size > 1) "已将 ${ids.size} 条笔记移到回收站" else "已移到回收站",
        actionLabel = "撤销",
        withDismissAction = true,
    )
    if (result == SnackbarResult.ActionPerformed) {
        ids.forEach { container.restoreNote(it) }
    }
}

suspend fun favoriteSelected(
    container: AppContainer,
    ids: List<String>,
    snackbar: SnackbarHostState,
) {
    val result = container.repo.favoriteMany(ids)
    snackbar.showSnackbar(
        message = BatchFavorite.snackbarMessage(result),
        withDismissAction = true,
    )
}

suspend fun tagSelected(
    container: AppContainer,
    ids: List<String>,
    tagName: String,
    snackbar: SnackbarHostState,
) {
    if (!TagNames.isValid(tagName)) {
        snackbar.showSnackbar("标签名称不能为空，且不超过 24 个字")
        return
    }
    val result = runCatching { container.repo.tagMany(ids, tagName) }
        .getOrElse {
            snackbar.showSnackbar(it.message ?: "无法添加标签")
            return
        }
    snackbar.showSnackbar(
        message = BatchTag.snackbarMessage(result),
        withDismissAction = true,
    )
}

@Composable
fun BatchTagDialog(
    existingTags: List<String>,
    onPick: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var draft by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(BatchTag.DIALOG_TITLE) },
        text = {
            Column {
                Text(if (existingTags.isEmpty()) BatchTag.EMPTY_TAGS else BatchTag.EXISTING)
                existingTags.forEach { name ->
                    TextButton(onClick = { onPick(name) }) { Text(name) }
                }
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    label = { Text(BatchTag.NEW_TAG) },
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onPick(draft) },
                enabled = draft.isNotBlank(),
            ) { Text(BatchTag.CONFIRM) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

suspend fun archiveWithUndo(
    container: AppContainer,
    ids: List<String>,
    snackbar: SnackbarHostState,
) {
    val result = container.repo.archiveMany(ids)
    val snack = snackbar.showSnackbar(
        message = BatchArchive.snackbarMessage(result),
        actionLabel = if (result.archivedIds.isNotEmpty()) BatchArchive.UNDO else null,
        withDismissAction = true,
    )
    if (snack == SnackbarResult.ActionPerformed) {
        container.repo.unarchiveMany(result.archivedIds)
    }
}

class SelectedNotesExportController(
    val start: (List<String>) -> Unit,
)

@Composable
fun rememberSelectedNotesExport(
    container: AppContainer,
    snackbar: SnackbarHostState,
    onFinished: () -> Unit,
): SelectedNotesExportController {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pendingIds by remember { mutableStateOf<List<String>?>(null) }
    var confirmBody by remember { mutableStateOf<String?>(null) }
    val saver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        val ids = pendingIds
        pendingIds = null
        if (uri == null || ids == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                val tmp = File(container.files.exportDir, "superbook-selected-notes.zip")
                val result = withContext(Dispatchers.IO) {
                    MarkdownExporter.writeSelectedNotesZip(container, ids, tmp)
                }
                if (result.exported <= 0) {
                    if (tmp.exists()) tmp.delete()
                    return@runCatching result
                }
                context.contentResolver.openOutputStream(uri)?.use { out -> tmp.inputStream().use { it.copyTo(out) } }
                    ?: error("无法写入所选位置")
                result
            }.onSuccess { result ->
                snackbar.showSnackbar(SelectedNotesMarkdownExport.resultMessage(result.exported, result.skippedLocked))
                onFinished()
            }.onFailure {
                snackbar.showSnackbar(it.message ?: "无法导出所选笔记")
            }
        }
    }
    val body = confirmBody
    if (body != null) {
        AlertDialog(
            onDismissRequest = {
                confirmBody = null
                pendingIds = null
            },
            title = { Text(SelectedNotesMarkdownExport.TITLE) },
            text = { Text(body) },
            confirmButton = {
                TextButton(onClick = {
                    confirmBody = null
                    saver.launch("superbook-selected-notes.zip")
                }) { Text(SelectedNotesMarkdownExport.CONFIRM) }
            },
            dismissButton = {
                TextButton(onClick = {
                    confirmBody = null
                    pendingIds = null
                }) { Text("取消") }
            },
        )
    }
    return SelectedNotesExportController(
        start = { ids ->
            scope.launch {
                val plan = MarkdownExporter.previewSelectedNotes(container, ids)
                if (plan.exported <= 0 && plan.skippedLocked > 0) {
                    snackbar.showSnackbar(SelectedNotesMarkdownExport.ALL_LOCKED)
                    return@launch
                }
                if (plan.exported <= 0) {
                    snackbar.showSnackbar(SelectedNotesMarkdownExport.EMPTY)
                    return@launch
                }
                pendingIds = ids
                confirmBody = SelectedNotesMarkdownExport.confirmBody(plan.exported, plan.skippedLocked)
            }
        },
    )
}

@Composable
fun rememberNoteSnackbar(): SnackbarHostState = remember { SnackbarHostState() }

@Composable
fun NoteSnackbarHost(state: SnackbarHostState, modifier: Modifier = Modifier) {
    SnackbarHost(hostState = state, modifier = modifier)
}
