package app.superbook.notes.ui.archive

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import app.superbook.notes.AppContainer
import app.superbook.notes.data.prefs.AppSettings
import app.superbook.notes.domain.AccessibilityCopy
import app.superbook.notes.domain.ArchiveExport
import app.superbook.notes.domain.ArchiveSearch
import app.superbook.notes.domain.ArchiveSort
import app.superbook.notes.domain.ArchiveSortNote
import app.superbook.notes.domain.BatchUnarchive
import app.superbook.notes.domain.NoteArchive
import app.superbook.notes.ui.components.EmptyStateMotion
import app.superbook.notes.ui.components.GlassSurface
import app.superbook.notes.ui.components.SearchBarField
import app.superbook.notes.ui.components.SecondaryScaffold
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ArchiveScreen(container: AppContainer, onBack: () -> Unit, onOpen: (String) -> Unit) {
    val notes by container.repo.observeArchived().collectAsState(initial = emptyList())
    val notebooks by container.repo.notebooks().collectAsState(initial = emptyList())
    val settings by container.settings.settings.collectAsState(initial = AppSettings())
    val names = notebooks.associate { it.uuid to it.name }
    val sessionRev by container.session.revision.collectAsState()
    val sort = ArchiveSort.normalize(settings.archiveSort)
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var lockedIds by remember { mutableStateOf(setOf<String>()) }
    var status by remember { mutableStateOf<String?>(null) }
    var statusError by remember { mutableStateOf(true) }
    var query by remember { mutableStateOf("") }
    var searchedNotes by remember { mutableStateOf(notes) }
    var selectedIds by remember { mutableStateOf(setOf<String>()) }
    var exportConfirm by remember { mutableStateOf(false) }
    var exportPreview by remember { mutableStateOf("") }
    val searching = query.isNotBlank()
    val source = if (query.isBlank()) notes else searchedNotes
    val visibleNotes = remember(source, sort, lockedIds, sessionRev) {
        val arranged = ArchiveSort.arrange(
            source.map { note ->
                ArchiveSortNote(
                    uuid = note.uuid,
                    title = if (note.uuid in lockedIds) NoteArchive.LOCKED_TITLE else container.repo.displayTitle(note),
                    updatedAt = note.updatedAt,
                    archivedAt = note.archivedAt,
                )
            },
            sort,
        )
        val byId = source.associateBy { it.uuid }
        arranged.mapNotNull { byId[it.uuid] }
    }
    val visibleIds = visibleNotes.map { it.uuid }
    val selectableIds = BatchUnarchive.selectableIds(visibleIds, lockedIds)
    val selecting = selectedIds.isNotEmpty()
    val noSearchHits = searching && visibleNotes.isEmpty()

    val exportSaver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(ArchiveExport.MIME)) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                ArchiveExport.refuseIfAppLocked(
                    container.settings.lockEnabled(),
                    container.session.appUnlocked,
                )?.let { error(it) }
                val plan = container.repo.archiveExportPlan()
                if (plan.items.isEmpty()) {
                    error(
                        if (plan.skippedLocked > 0) {
                            ArchiveExport.resultMessage(0, plan.skippedLocked)
                        } else {
                            ArchiveExport.EMPTY
                        },
                    )
                }
                val markdown = ArchiveExport.markdown(plan.items)
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(markdown.toByteArray(Charsets.UTF_8))
                    } ?: error(ArchiveExport.WRITE_FAILED)
                }
                plan
            }.onSuccess { plan ->
                statusError = false
                status = ArchiveExport.resultMessage(plan.exported, plan.skippedLocked)
            }.onFailure {
                statusError = true
                status = it.message ?: "无法导出已归档"
            }
        }
    }

    LaunchedEffect(notes, sessionRev) {
        lockedIds = notes.filter { container.repo.isNoteLocked(it) }.map { it.uuid }.toSet()
    }

    LaunchedEffect(query, notes, sessionRev) {
        searchedNotes = if (query.isBlank()) notes else container.repo.searchArchived(query)
    }

    LaunchedEffect(visibleIds, lockedIds) {
        selectedIds = BatchUnarchive.pruneSelection(selectedIds, visibleIds, lockedIds)
    }

    SecondaryScaffold(title = "已归档", onBack = onBack) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            Text(
                "归档的笔记仍留在这台手机，不会进入回收站。取消归档后会回到原来的笔记本。锁定笔记本里的标题要先解锁才能看到。",
                modifier = Modifier.padding(16.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            SearchBarField(
                value = query,
                onValueChange = { query = it },
                placeholder = ArchiveSearch.PLACEHOLDER,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
            if (searching) {
                TextButton(onClick = { query = "" }, modifier = Modifier.padding(horizontal = 8.dp)) {
                    Text(ArchiveSearch.CLEAR)
                }
            }
            if (notes.isNotEmpty() || searching) {
                Row(
                    Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    listOf(ArchiveSort.ARCHIVED, ArchiveSort.UPDATED, ArchiveSort.TITLE).forEach { mode ->
                        val selectedSort = sort == mode
                        val label = ArchiveSort.label(mode)
                        FilterChip(
                            selected = selectedSort,
                            onClick = { scope.launch { container.settings.setArchiveSort(mode) } },
                            label = {
                                Text(if (selectedSort) "${AccessibilityCopy.selectedCue()} $label" else label)
                            },
                            leadingIcon = if (selectedSort) {
                                { Icon(Icons.Filled.Check, contentDescription = null) }
                            } else {
                                null
                            },
                            modifier = Modifier.semantics {
                                contentDescription = AccessibilityCopy.chipContentDescription("排序$label", selectedSort)
                                stateDescription = if (selectedSort) "已选中" else "未选中"
                            },
                        )
                    }
                }
            }
            Row(Modifier.padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (notes.isNotEmpty()) {
                    TextButton(onClick = {
                        selectedIds = if (selecting) emptySet() else selectableIds.toSet()
                    }) { Text(if (selecting) BatchUnarchive.CLEAR_SELECTION else BatchUnarchive.SELECT_ALL) }
                    TextButton(onClick = {
                        scope.launch {
                            if (selectedIds.isEmpty()) {
                                statusError = true
                                status = BatchUnarchive.NONE_SELECTED
                                return@launch
                            }
                            val ids = selectedIds.toList()
                            runCatching { container.repo.unarchiveSelected(ids) }
                                .onSuccess { result ->
                                    selectedIds = emptySet()
                                    statusError = result.unarchivedCount == 0
                                    status = BatchUnarchive.successMessage(result)
                                }
                                .onFailure {
                                    statusError = true
                                    status = it.message ?: NoteArchive.ARCHIVE_LOCKED
                                }
                        }
                    }) { Text(BatchUnarchive.ACTION) }
                }
                TextButton(onClick = {
                    scope.launch {
                        ArchiveExport.refuseIfAppLocked(
                            container.settings.lockEnabled(),
                            container.session.appUnlocked,
                        )?.let { message ->
                            statusError = true
                            status = message
                            return@launch
                        }
                        val plan = container.repo.archiveExportPlan()
                        if (plan.items.isEmpty()) {
                            statusError = true
                            status = if (plan.skippedLocked > 0) {
                                ArchiveExport.resultMessage(0, plan.skippedLocked)
                            } else {
                                ArchiveExport.EMPTY
                            }
                        } else {
                            exportPreview = ArchiveExport.confirmBody(plan.exported, plan.skippedLocked)
                            exportConfirm = true
                        }
                    }
                }) { Text(ArchiveExport.ACTION) }
            }
            Text(
                ArchiveExport.notice(),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp),
            )
            if (status != null) {
                Text(
                    status!!,
                    modifier = Modifier.padding(horizontal = 16.dp),
                    color = if (statusError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (notes.isEmpty()) {
                EmptyStateMotion(NoteArchive.EMPTY_TITLE, NoteArchive.EMPTY_BODY, Modifier.weight(1f))
            } else if (noSearchHits) {
                EmptyStateMotion(ArchiveSearch.EMPTY_TITLE, ArchiveSearch.EMPTY_BODY, Modifier.weight(1f))
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(visibleNotes, key = { it.uuid }) { note ->
                        val locked = note.uuid in lockedIds
                        val archivedAt = note.archivedAt ?: note.updatedAt
                        GlassSurface(Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(16.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Checkbox(
                                        checked = note.uuid in selectedIds,
                                        onCheckedChange = { checked ->
                                            if (locked) {
                                                statusError = true
                                                status = BatchUnarchive.LOCKED_HINT
                                            } else {
                                                selectedIds = if (checked) selectedIds + note.uuid else selectedIds - note.uuid
                                            }
                                        },
                                        enabled = !locked,
                                    )
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            if (locked) NoteArchive.LOCKED_TITLE else container.repo.displayTitle(note),
                                            style = MaterialTheme.typography.titleMedium,
                                        )
                                        Text(
                                            if (locked) {
                                                NoteArchive.LOCKED_HINT
                                            } else {
                                                (names[note.notebookUuid] ?: "未分类") + " · 归档于 " +
                                                    SimpleDateFormat("M月d日 HH:mm", Locale.CHINA).format(Date(archivedAt))
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                                Row {
                                    TextButton(
                                        onClick = {
                                            if (locked) {
                                                statusError = true
                                                status = NoteArchive.LOCKED_HINT
                                            } else {
                                                status = null
                                                onOpen(note.uuid)
                                            }
                                        },
                                        enabled = !locked,
                                    ) { Text("打开") }
                                    TextButton(
                                        onClick = {
                                            scope.launch {
                                                runCatching { container.repo.unarchive(note.uuid) }
                                                    .onSuccess {
                                                        selectedIds = selectedIds - note.uuid
                                                        status = null
                                                    }
                                                    .onFailure {
                                                        statusError = true
                                                        status = it.message ?: NoteArchive.ARCHIVE_LOCKED
                                                    }
                                            }
                                        },
                                        enabled = !locked,
                                    ) { Text("取消归档") }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    if (exportConfirm) {
        AlertDialog(
            onDismissRequest = { exportConfirm = false },
            title = { Text(ArchiveExport.ACTION) },
            text = { Text(exportPreview) },
            confirmButton = {
                TextButton(onClick = {
                    exportConfirm = false
                    exportSaver.launch(ArchiveExport.FILE_NAME)
                }) { Text(ArchiveExport.CONFIRM) }
            },
            dismissButton = { TextButton(onClick = { exportConfirm = false }) { Text("取消") } },
        )
    }
}
