package app.superbook.notes.ui.recent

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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import app.superbook.notes.AppContainer
import app.superbook.notes.data.db.NoteEntity
import app.superbook.notes.data.prefs.AppSettings
import app.superbook.notes.domain.AccessibilityCopy
import app.superbook.notes.domain.BatchRemoveRecent
import app.superbook.notes.domain.RecentOpenCandidate
import app.superbook.notes.domain.RecentOpenMath
import app.superbook.notes.domain.RecentOpenSearch
import app.superbook.notes.domain.RecentOpenSort
import app.superbook.notes.ui.components.EmptyStateMotion
import app.superbook.notes.ui.components.SearchBarField
import app.superbook.notes.ui.components.SecondaryScaffold
import app.superbook.notes.ui.home.NoteCard
import app.superbook.notes.ui.home.notePreview
import kotlinx.coroutines.launch

@Composable
fun RecentOpenScreen(
    container: AppContainer,
    onBack: () -> Unit,
    onOpen: (String) -> Unit,
    onUnfinishedTodos: () -> Unit = {},
) {
    val settings by container.settings.settings.collectAsState(initial = AppSettings())
    val sort = RecentOpenSort.normalize(settings.recentOpenSort)
    val notebooks by container.repo.notebooks().collectAsState(initial = emptyList())
    val names = notebooks.associate { it.uuid to it.name }
    val sessionRev by container.session.revision.collectAsState()
    var notesById by remember { mutableStateOf<Map<String, NoteEntity>>(emptyMap()) }
    var previews by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var query by remember { mutableStateOf("") }
    var searchedNotes by remember { mutableStateOf<List<NoteEntity>>(emptyList()) }
    var confirmClear by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf(setOf<String>()) }
    var lockedIds by remember { mutableStateOf(setOf<String>()) }
    var status by remember { mutableStateOf<String?>(null) }
    var statusError by remember { mutableStateOf(true) }
    val searching = query.isNotBlank()
    val scope = rememberCoroutineScope()

    LaunchedEffect(settings.recentOpens, sessionRev) {
        val loaded = mutableMapOf<String, NoteEntity>()
        settings.recentOpens.forEach { entry ->
            val note = container.repo.getNote(entry.uuid) ?: return@forEach
            loaded[note.uuid] = note
        }
        notesById = loaded
        lockedIds = loaded.values.filter { container.repo.isNoteLocked(it) }.map { it.uuid }.toSet()
        previews = loaded.values.associate { note ->
            val locked = note.uuid in lockedIds ||
                (note.encrypted && (note.notebookUuid == null || !container.session.isNotebookUnlocked(note.notebookUuid)))
            note.uuid to if (locked) "" else notePreview(container, note)
        }
    }
    LaunchedEffect(query, settings.recentOpens, sessionRev) {
        searchedNotes = if (query.isBlank()) emptyList() else container.repo.searchRecentOpens(query)
    }

    val visible = RecentOpenMath.visible(settings.recentOpens) { uuid ->
        val note = notesById[uuid] ?: return@visible null
        val locked = uuid in lockedIds ||
            (note.encrypted && (note.notebookUuid == null || !container.session.isNotebookUnlocked(note.notebookUuid)))
        RecentOpenCandidate(
            title = if (locked) "" else container.repo.displayTitle(note),
            locked = locked,
            deleted = note.deletedAt != null,
            archived = note.archivedAt != null,
        )
    }
    val searchedVisible = searchedNotes.mapNotNull { note ->
        visible.firstOrNull { it.uuid == note.uuid && !it.locked }
    }
    val listed = remember(searching, searchedVisible, visible, sort) {
        RecentOpenSort.arrange(if (searching) searchedVisible else visible, sort)
    }
    val visibleIds = listed.map { it.uuid }
    val selectableIds = BatchRemoveRecent.selectableIds(visibleIds, lockedIds + listed.filter { it.locked }.map { it.uuid })
    val selecting = selectedIds.isNotEmpty()
    val noSearchHits = searching && listed.isEmpty() && visible.isNotEmpty()

    LaunchedEffect(visibleIds, lockedIds, listed) {
        val hidden = lockedIds + listed.filter { it.locked }.map { it.uuid }.toSet()
        selectedIds = BatchRemoveRecent.pruneSelection(selectedIds, visibleIds, hidden)
    }

    SecondaryScaffold(
        title = "最近打开",
        onBack = onBack,
        actions = {
            TextButton(onClick = onUnfinishedTodos) { Text("未完成待办") }
            if (settings.recentOpens.isNotEmpty()) {
                TextButton(onClick = { confirmClear = true }) {
                    Text(RecentOpenSearch.CLEAR_HISTORY)
                }
            }
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            if (visible.isNotEmpty() || searching) {
                SearchBarField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = RecentOpenSearch.PLACEHOLDER,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
                if (searching) {
                    TextButton(onClick = { query = "" }, modifier = Modifier.padding(horizontal = 8.dp)) {
                        Text(RecentOpenSearch.CLEAR)
                    }
                }
                Row(
                    Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    listOf(RecentOpenSort.TIME, RecentOpenSort.TITLE).forEach { mode ->
                        val selectedSort = sort == mode
                        val label = RecentOpenSort.label(mode)
                        FilterChip(
                            selected = selectedSort,
                            onClick = { scope.launch { container.settings.setRecentOpenSort(mode) } },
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
            if (listed.isNotEmpty()) {
                Row(Modifier.padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = {
                        selectedIds = if (selecting) emptySet() else selectableIds.toSet()
                    }) { Text(if (selecting) BatchRemoveRecent.CLEAR_SELECTION else BatchRemoveRecent.SELECT_ALL) }
                    TextButton(onClick = {
                        scope.launch {
                            if (selectedIds.isEmpty()) {
                                statusError = true
                                status = BatchRemoveRecent.NONE_SELECTED
                                return@launch
                            }
                            val ids = selectedIds.toList()
                            runCatching { container.repo.removeSelectedRecentOpens(ids) }
                                .onSuccess { result ->
                                    selectedIds = emptySet()
                                    statusError = result.removedCount == 0
                                    status = BatchRemoveRecent.successMessage(result)
                                }
                                .onFailure {
                                    statusError = true
                                    status = it.message ?: "无法从最近打开移除"
                                }
                        }
                    }) { Text(BatchRemoveRecent.ACTION) }
                }
                Text(
                    BatchRemoveRecent.KEEP_NOTES,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp),
                )
            }
            if (status != null) {
                Text(
                    status!!,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                    color = if (statusError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (visible.isEmpty() && !searching) {
                EmptyStateMotion("还没有最近打开的笔记", "打开一条笔记后，会出现在这里。最多保留 20 条。", Modifier.weight(1f))
            } else if (noSearchHits) {
                Column(Modifier.weight(1f).fillMaxWidth()) {
                    EmptyStateMotion(RecentOpenSearch.EMPTY_TITLE, RecentOpenSearch.EMPTY_BODY, Modifier.weight(1f))
                    TextButton(
                        onClick = { query = "" },
                        modifier = Modifier.align(Alignment.CenterHorizontally).padding(bottom = 16.dp),
                    ) { Text(RecentOpenSearch.CLEAR) }
                }
            } else if (listed.isEmpty()) {
                EmptyStateMotion("还没有最近打开的笔记", "打开一条笔记后，会出现在这里。最多保留 20 条。", Modifier.weight(1f))
            } else {
                LazyColumn(
                    Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(listed, key = { it.uuid }) { item ->
                        val note = notesById[item.uuid] ?: searchedNotes.firstOrNull { it.uuid == item.uuid } ?: return@items
                        val locked = item.locked
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                checked = item.uuid in selectedIds,
                                onCheckedChange = { checked ->
                                    if (locked) {
                                        statusError = true
                                        status = BatchRemoveRecent.LOCKED_HINT
                                    } else {
                                        selectedIds = if (checked) selectedIds + item.uuid else selectedIds - item.uuid
                                    }
                                },
                                enabled = !locked,
                            )
                            Column(Modifier.weight(1f)) {
                                if (locked) {
                                    NoteCard(
                                        note = note,
                                        notebookName = names[note.notebookUuid],
                                        title = RecentOpenMath.LOCKED_TITLE,
                                        onOpen = onOpen,
                                        snippet = "解锁笔记本后才能看到标题。",
                                        container = container,
                                        selected = item.uuid in selectedIds,
                                        selecting = selecting,
                                    )
                                } else {
                                    NoteCard(
                                        note = note,
                                        notebookName = names[note.notebookUuid],
                                        title = item.title,
                                        onOpen = onOpen,
                                        snippet = previews[note.uuid],
                                        container = container,
                                        selected = item.uuid in selectedIds,
                                        selecting = selecting,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text(RecentOpenSearch.CONFIRM_TITLE) },
            text = { Text(RecentOpenSearch.CONFIRM_BODY) },
            confirmButton = {
                TextButton(onClick = {
                    confirmClear = false
                    query = ""
                    selectedIds = emptySet()
                    scope.launch { container.settings.clearRecentOpens() }
                }) { Text(RecentOpenSearch.CONFIRM_ACTION) }
            },
            dismissButton = {
                TextButton(onClick = { confirmClear = false }) { Text(RecentOpenSearch.CONFIRM_CANCEL) }
            },
        )
    }
}
