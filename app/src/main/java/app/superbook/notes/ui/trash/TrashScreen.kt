package app.superbook.notes.ui.trash

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import app.superbook.notes.AppContainer
import app.superbook.notes.domain.Limits
import app.superbook.notes.domain.TrashRestore
import app.superbook.notes.domain.TrashSearch
import app.superbook.notes.ui.components.EmptyStateMotion
import app.superbook.notes.ui.components.GlassSurface
import app.superbook.notes.ui.components.SearchBarField
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrashScreen(container: AppContainer, onBack: () -> Unit) {
    val notes by container.repo.trash().collectAsState(initial = emptyList())
    val notebooks by container.repo.trashNotebooks().collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()
    var confirmId by remember { mutableStateOf<String?>(null) }
    var confirmNotebookId by remember { mutableStateOf<String?>(null) }
    var selectedNotes by remember { mutableStateOf(setOf<String>()) }
    var selectedNotebooks by remember { mutableStateOf(setOf<String>()) }
    var confirmBatchDelete by remember { mutableStateOf(false) }
    var confirmEmpty by remember { mutableStateOf(false) }
    var confirmEmptyAgain by remember { mutableStateOf(false) }
    var missingNotebookNote by remember { mutableStateOf<String?>(null) }
    var status by remember { mutableStateOf<String?>(null) }
    var query by remember { mutableStateOf("") }
    var searchedNotes by remember { mutableStateOf(notes) }
    val sessionRev by container.session.revision.collectAsState()
    val now = System.currentTimeMillis()
    val visibleNotebooks = if (query.isBlank()) notebooks else notebooks.filter { it.name.contains(query.trim(), ignoreCase = true) }
    val visibleNotes = if (query.isBlank()) notes else searchedNotes
    val selecting = selectedNotes.isNotEmpty() || selectedNotebooks.isNotEmpty()
    val searching = query.isNotBlank()
    val noSearchHits = searching && visibleNotes.isEmpty() && visibleNotebooks.isEmpty()

    LaunchedEffect(query, notes, sessionRev) {
        searchedNotes = if (query.isBlank()) notes else container.repo.searchTrash(query)
    }

    app.superbook.notes.ui.components.SecondaryScaffold(title = "回收站", onBack = onBack) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            Text(
                "删除的笔记和笔记本会保留 ${Limits.TRASH_RETENTION_DAYS} 天。提醒会先停掉，恢复时再安排。锁定笔记本里的内容要先解锁才能看到。",
                modifier = Modifier.padding(16.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            SearchBarField(
                value = query,
                onValueChange = { query = it },
                placeholder = TrashSearch.PLACEHOLDER,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
            if (searching) {
                TextButton(onClick = { query = "" }, modifier = Modifier.padding(horizontal = 8.dp)) {
                    Text(TrashSearch.CLEAR)
                }
            }
            if (notes.isNotEmpty() || notebooks.isNotEmpty()) {
                Row(Modifier.padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = {
                        if (selecting) {
                            selectedNotes = emptySet()
                            selectedNotebooks = emptySet()
                        } else {
                            selectedNotes = visibleNotes.map { it.uuid }.toSet()
                            selectedNotebooks = visibleNotebooks.map { it.uuid }.toSet()
                        }
                    }) { Text(if (selecting) "取消选择" else "全选") }
                    if (selecting) {
                        TextButton(onClick = {
                            scope.launch {
                                selectedNotebooks.forEach { container.restoreNotebook(it) }
                                selectedNotes.forEach { id ->
                                    runCatching { container.restoreNote(id) }
                                        .onFailure { missingNotebookNote = id }
                                }
                                selectedNotes = emptySet()
                                selectedNotebooks = emptySet()
                            }
                        }) { Text("恢复所选") }
                        TextButton(onClick = { confirmBatchDelete = true }) { Text("彻底删除所选") }
                    }
                    TextButton(onClick = { confirmEmpty = true }) { Text("清空回收站") }
                }
            }
            if (status != null) {
                Text(status!!, modifier = Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.error)
            }
            if (notes.isEmpty() && notebooks.isEmpty()) {
                EmptyStateMotion("回收站是空的", "删除的笔记和笔记本会在这里保留一段时间。", Modifier.weight(1f))
            } else if (noSearchHits) {
                EmptyStateMotion(TrashSearch.EMPTY_TITLE, TrashSearch.EMPTY_BODY, Modifier.weight(1f))
            } else LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(visibleNotebooks, key = { "nb-${it.uuid}" }) { notebook ->
                    val deletedAt = notebook.deletedAt ?: now
                    GlassSurface(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(
                                    checked = notebook.uuid in selectedNotebooks,
                                    onCheckedChange = { checked ->
                                        selectedNotebooks = if (checked) selectedNotebooks + notebook.uuid else selectedNotebooks - notebook.uuid
                                    },
                                )
                                Column(Modifier.weight(1f)) {
                                    Text(notebook.name, style = MaterialTheme.typography.titleMedium)
                                    Text("笔记本", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            Text(
                                "删除于 " + SimpleDateFormat("M月d日 HH:mm", Locale.CHINA).format(Date(deletedAt)) +
                                    " · 还剩 ${TrashRestore.remainingDays(deletedAt, now)} 天",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Row {
                                TextButton(onClick = { scope.launch { container.restoreNotebook(notebook.uuid) } }) { Text("恢复笔记本和笔记") }
                                TextButton(onClick = { confirmNotebookId = notebook.uuid }) { Text("彻底删除") }
                            }
                        }
                    }
                }
                items(visibleNotes, key = { it.uuid }) { note ->
                    val deletedAt = note.deletedAt ?: now
                    GlassSurface(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(
                                    checked = note.uuid in selectedNotes,
                                    onCheckedChange = { checked ->
                                        selectedNotes = if (checked) selectedNotes + note.uuid else selectedNotes - note.uuid
                                    },
                                )
                                Text(container.repo.displayTitle(note), style = MaterialTheme.typography.titleMedium)
                            }
                            Text(
                                "删除于 " + SimpleDateFormat("M月d日 HH:mm", Locale.CHINA).format(Date(deletedAt)) +
                                    " · 还剩 ${TrashRestore.remainingDays(deletedAt, now)} 天",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Row {
                                TextButton(onClick = {
                                    scope.launch {
                                        runCatching { container.restoreNote(note.uuid) }
                                            .onFailure {
                                                missingNotebookNote = note.uuid
                                                status = it.message
                                            }
                                    }
                                }) { Text("恢复") }
                                TextButton(onClick = { confirmId = note.uuid }) { Text("彻底删除") }
                            }
                        }
                    }
                }
            }
        }
    }
    if (confirmId != null) {
        AlertDialog(
            onDismissRequest = { confirmId = null },
            title = { Text("彻底删除") },
            text = { Text("这条笔记和它的附件会被立即删除，无法恢复。") },
            confirmButton = {
                TextButton(onClick = {
                    val id = confirmId
                    confirmId = null
                    if (id != null) scope.launch { container.permanentlyDelete(id) }
                }) { Text("删除") }
            },
            dismissButton = { TextButton(onClick = { confirmId = null }) { Text("取消") } },
        )
    }
    if (confirmNotebookId != null) {
        AlertDialog(
            onDismissRequest = { confirmNotebookId = null },
            title = { Text("彻底删除笔记本") },
            text = { Text("这个笔记本和其中仍在回收站的笔记、附件会被立即删除，无法恢复。") },
            confirmButton = {
                TextButton(onClick = {
                    val id = confirmNotebookId
                    confirmNotebookId = null
                    if (id != null) scope.launch { container.permanentlyDeleteNotebook(id) }
                }) { Text("删除") }
            },
            dismissButton = { TextButton(onClick = { confirmNotebookId = null }) { Text("取消") } },
        )
    }
    if (confirmBatchDelete) {
        AlertDialog(
            onDismissRequest = { confirmBatchDelete = false },
            title = { Text("彻底删除所选") },
            text = { Text("将永久删除 ${selectedNotes.size} 条笔记和 ${selectedNotebooks.size} 个笔记本，附件也会一起清理。") },
            confirmButton = {
                TextButton(onClick = {
                    confirmBatchDelete = false
                    scope.launch {
                        selectedNotes.forEach { container.permanentlyDelete(it) }
                        selectedNotebooks.forEach { container.permanentlyDeleteNotebook(it) }
                        selectedNotes = emptySet()
                        selectedNotebooks = emptySet()
                    }
                }) { Text("删除") }
            },
            dismissButton = { TextButton(onClick = { confirmBatchDelete = false }) { Text("取消") } },
        )
    }
    if (confirmEmpty) {
        AlertDialog(
            onDismissRequest = { confirmEmpty = false },
            title = { Text("清空回收站") },
            text = { Text("回收站里的笔记、笔记本和附件都会被删除。请再确认一次。") },
            confirmButton = {
                TextButton(onClick = {
                    confirmEmpty = false
                    confirmEmptyAgain = true
                }) { Text("继续") }
            },
            dismissButton = { TextButton(onClick = { confirmEmpty = false }) { Text("取消") } },
        )
    }
    if (confirmEmptyAgain) {
        AlertDialog(
            onDismissRequest = { confirmEmptyAgain = false },
            title = { Text("确认清空") },
            text = { Text("清空后无法恢复。确定要删除回收站中的全部内容吗？") },
            confirmButton = {
                TextButton(onClick = {
                    confirmEmptyAgain = false
                    scope.launch { container.emptyTrash() }
                }) { Text("清空") }
            },
            dismissButton = { TextButton(onClick = { confirmEmptyAgain = false }) { Text("取消") } },
        )
    }
    val orphanNote = missingNotebookNote
    if (orphanNote != null) {
        AlertDialog(
            onDismissRequest = { missingNotebookNote = null },
            title = { Text("原笔记本已不存在") },
            text = { Text("可以把这条笔记恢复到未分类，或取消后先恢复笔记本。") },
            confirmButton = {
                TextButton(onClick = {
                    missingNotebookNote = null
                    scope.launch { container.restoreNoteToNotebook(orphanNote, null) }
                }) { Text("恢复到未分类") }
            },
            dismissButton = { TextButton(onClick = { missingNotebookNote = null }) { Text("取消") } },
        )
    }
}
