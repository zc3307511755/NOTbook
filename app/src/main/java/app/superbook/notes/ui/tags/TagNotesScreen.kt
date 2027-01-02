package app.superbook.notes.ui.tags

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
import app.superbook.notes.data.db.NoteEntity
import app.superbook.notes.data.db.TagEntity
import app.superbook.notes.data.prefs.AppSettings
import app.superbook.notes.domain.AccessibilityCopy
import app.superbook.notes.domain.BatchRemoveTag
import app.superbook.notes.domain.TagNotes
import app.superbook.notes.domain.TagNotesExport
import app.superbook.notes.domain.TagNotesSearch
import app.superbook.notes.domain.TagNotesSort
import app.superbook.notes.domain.TagNotesSortNote
import app.superbook.notes.ui.components.EmptyStateMotion
import app.superbook.notes.ui.components.GlassSurface
import app.superbook.notes.ui.components.SearchBarField
import app.superbook.notes.ui.components.SecondaryScaffold
import app.superbook.notes.ui.components.TagChip
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun TagNotesScreen(
    container: AppContainer,
    tagId: String,
    onBack: () -> Unit,
    onOpen: (String) -> Unit,
) {
    val notebooks by container.repo.notebooks().collectAsState(initial = emptyList())
    val names = notebooks.associate { it.uuid to it.name }
    val settings by container.settings.settings.collectAsState(initial = AppSettings())
    val sessionRev by container.session.revision.collectAsState()
    val sort = TagNotesSort.normalize(settings.tagNotesSort)
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var tag by remember { mutableStateOf<TagEntity?>(null) }
    var notes by remember { mutableStateOf<List<NoteEntity>>(emptyList()) }
    var loaded by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var searchedNotes by remember { mutableStateOf(notes) }
    var lockedIds by remember { mutableStateOf(setOf<String>()) }
    var selectedIds by remember { mutableStateOf(setOf<String>()) }
    var status by remember { mutableStateOf<String?>(null) }
    var statusError by remember { mutableStateOf(true) }
    var exportConfirm by remember { mutableStateOf(false) }
    var exportPreview by remember { mutableStateOf("") }
    val searching = query.isNotBlank()
    val source = if (searching) searchedNotes else notes
    val visibleNotes = remember(source, sort, lockedIds, sessionRev) {
        val arranged = TagNotesSort.arrange(
            source.map { note ->
                TagNotesSortNote(
                    uuid = note.uuid,
                    title = container.repo.displayTitle(note),
                    createdAt = note.createdAt,
                    updatedAt = note.updatedAt,
                )
            },
            sort,
        )
        val byId = source.associateBy { it.uuid }
        arranged.mapNotNull { byId[it.uuid] }
    }
    val visibleIds = visibleNotes.map { it.uuid }
    val selectableIds = BatchRemoveTag.selectableIds(visibleIds, lockedIds)
    val selecting = selectedIds.isNotEmpty()
    val noSearchHits = searching && visibleNotes.isEmpty()

    val exportSaver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(TagNotesExport.MIME)) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                TagNotesExport.refuseIfAppLocked(
                    container.settings.lockEnabled(),
                    container.session.appUnlocked,
                )?.let { error(it) }
                val plan = container.repo.tagNotesExportPlan(tagId)
                if (plan.items.isEmpty()) {
                    error(
                        if (plan.skippedLocked > 0) {
                            TagNotesExport.resultMessage(0, plan.skippedLocked)
                        } else {
                            TagNotesExport.EMPTY
                        },
                    )
                }
                val markdown = TagNotesExport.markdown(plan.items, plan.tagName)
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(markdown.toByteArray(Charsets.UTF_8))
                    } ?: error(TagNotesExport.WRITE_FAILED)
                }
                plan
            }.onSuccess { plan ->
                statusError = false
                status = TagNotesExport.resultMessage(plan.exported, plan.skippedLocked)
            }.onFailure {
                statusError = true
                status = it.message ?: "无法导出该标签笔记"
            }
        }
    }

    suspend fun reload() {
        tag = container.repo.getTag(tagId)
        notes = container.repo.liveNotesForTag(tagId)
        lockedIds = notes.filter { container.repo.isNoteLocked(it) }.map { it.uuid }.toSet()
        loaded = true
    }

    LaunchedEffect(tagId, sessionRev) {
        reload()
    }
    LaunchedEffect(query, notes, sessionRev, tagId) {
        searchedNotes = if (query.isBlank()) notes else container.repo.searchLiveNotesForTag(tagId, query)
    }
    LaunchedEffect(visibleIds, lockedIds) {
        selectedIds = BatchRemoveTag.pruneSelection(selectedIds, visibleIds, lockedIds)
    }

    val title = tag?.name ?: "标签"
    SecondaryScaffold(title = title, onBack = onBack) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 18.dp)) {
            if (tag != null) {
                TagChip(
                    name = tag!!.name,
                    colorId = tag!!.color,
                    modifier = Modifier.padding(vertical = 8.dp),
                )
            }
            Text(
                "这里只列出使用这个标签、且未归档、未删除的笔记。锁定笔记本未解锁时，不会显示其中的标题或正文。${BatchRemoveTag.KEEP_NOTES}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 8.dp),
            )
            if (notes.isNotEmpty() || searching) {
                SearchBarField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = TagNotesSearch.PLACEHOLDER,
                    modifier = Modifier.padding(vertical = 4.dp),
                )
                if (searching) {
                    TextButton(onClick = { query = "" }) { Text(TagNotesSearch.CLEAR) }
                }
                Row(
                    Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    listOf(TagNotesSort.UPDATED, TagNotesSort.CREATED, TagNotesSort.TITLE).forEach { mode ->
                        val selectedSort = sort == mode
                        val label = TagNotesSort.label(mode)
                        FilterChip(
                            selected = selectedSort,
                            onClick = { scope.launch { container.settings.setTagNotesSort(mode) } },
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
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (notes.isNotEmpty()) {
                    TextButton(onClick = {
                        selectedIds = if (selecting) emptySet() else selectableIds.toSet()
                    }) { Text(if (selecting) BatchRemoveTag.CLEAR_SELECTION else BatchRemoveTag.SELECT_ALL) }
                    TextButton(onClick = {
                        scope.launch {
                            if (selectedIds.isEmpty()) {
                                statusError = true
                                status = BatchRemoveTag.NONE_SELECTED
                                return@launch
                            }
                            val ids = selectedIds.toList()
                            runCatching { container.repo.removeTagFromSelected(tagId, ids) }
                                .onSuccess { result ->
                                    selectedIds = emptySet()
                                    statusError = result.changedCount == 0
                                    status = BatchRemoveTag.successMessage(result)
                                    reload()
                                }
                                .onFailure {
                                    statusError = true
                                    status = it.message ?: "无法从所选笔记移除标签"
                                }
                        }
                    }) { Text(BatchRemoveTag.ACTION) }
                }
                TextButton(onClick = {
                    scope.launch {
                        TagNotesExport.refuseIfAppLocked(
                            container.settings.lockEnabled(),
                            container.session.appUnlocked,
                        )?.let { message ->
                            statusError = true
                            status = message
                            return@launch
                        }
                        val plan = container.repo.tagNotesExportPlan(tagId)
                        if (plan.items.isEmpty()) {
                            statusError = true
                            status = if (plan.skippedLocked > 0) {
                                TagNotesExport.resultMessage(0, plan.skippedLocked)
                            } else {
                                TagNotesExport.EMPTY
                            }
                        } else {
                            exportPreview = TagNotesExport.confirmBody(plan.exported, plan.skippedLocked)
                            exportConfirm = true
                        }
                    }
                }) { Text(TagNotesExport.ACTION) }
            }
            Text(
                TagNotesExport.notice(),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 4.dp),
            )
            if (status != null) {
                Text(
                    status!!,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (statusError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 4.dp),
                )
            }
            if (loaded && notes.isEmpty() && !searching) {
                EmptyStateMotion(TagNotes.EMPTY_TITLE, TagNotes.EMPTY_BODY, Modifier.weight(1f))
            } else if (noSearchHits) {
                Column(Modifier.weight(1f).fillMaxWidth()) {
                    EmptyStateMotion(TagNotesSearch.EMPTY_TITLE, TagNotesSearch.EMPTY_BODY, Modifier.weight(1f))
                    TextButton(
                        onClick = { query = "" },
                        modifier = Modifier.align(Alignment.CenterHorizontally).padding(bottom = 16.dp),
                    ) { Text(TagNotesSearch.CLEAR) }
                }
            } else {
                LazyColumn(
                    Modifier.weight(1f),
                    contentPadding = PaddingValues(vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(visibleNotes, key = { it.uuid }) { note ->
                        val locked = note.uuid in lockedIds
                        GlassSurface(
                            modifier = Modifier.fillMaxWidth(),
                            onClick = { onOpen(note.uuid) },
                        ) {
                            Row(
                                Modifier.padding(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Checkbox(
                                    checked = note.uuid in selectedIds,
                                    onCheckedChange = { checked ->
                                        if (locked) {
                                            statusError = true
                                            status = BatchRemoveTag.LOCKED_HINT
                                        } else {
                                            selectedIds = if (checked) selectedIds + note.uuid else selectedIds - note.uuid
                                        }
                                    },
                                    enabled = !locked,
                                )
                                Column(Modifier.padding(8.dp).weight(1f)) {
                                    Text(
                                        container.repo.displayTitle(note),
                                        style = MaterialTheme.typography.titleMedium,
                                    )
                                    Text(
                                        TagNotes.notebookLabel(names[note.notebookUuid]),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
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
            title = { Text(TagNotesExport.ACTION) },
            text = { Text(exportPreview) },
            confirmButton = {
                TextButton(onClick = {
                    exportConfirm = false
                    exportSaver.launch(TagNotesExport.FILE_NAME)
                }) { Text(TagNotesExport.CONFIRM) }
            },
            dismissButton = { TextButton(onClick = { exportConfirm = false }) { Text("取消") } },
        )
    }
}
