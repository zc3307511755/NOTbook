package app.superbook.notes.ui.archive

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
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import app.superbook.notes.AppContainer
import app.superbook.notes.data.prefs.AppSettings
import app.superbook.notes.domain.AccessibilityCopy
import app.superbook.notes.domain.ArchiveSearch
import app.superbook.notes.domain.ArchiveSort
import app.superbook.notes.domain.ArchiveSortNote
import app.superbook.notes.domain.NoteArchive
import app.superbook.notes.ui.components.EmptyStateMotion
import app.superbook.notes.ui.components.GlassSurface
import app.superbook.notes.ui.components.SearchBarField
import app.superbook.notes.ui.components.SecondaryScaffold
import kotlinx.coroutines.launch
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
    var lockedIds by remember { mutableStateOf(setOf<String>()) }
    var status by remember { mutableStateOf<String?>(null) }
    var query by remember { mutableStateOf("") }
    var searchedNotes by remember { mutableStateOf(notes) }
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
    val noSearchHits = searching && visibleNotes.isEmpty()

    LaunchedEffect(notes, sessionRev) {
        lockedIds = notes.filter { container.repo.isNoteLocked(it) }.map { it.uuid }.toSet()
    }

    LaunchedEffect(query, notes, sessionRev) {
        searchedNotes = if (query.isBlank()) notes else container.repo.searchArchived(query)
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
            if (status != null) {
                Text(status!!, modifier = Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.error)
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
                                Row {
                                    TextButton(
                                        onClick = {
                                            if (locked) {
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
                                                    .onSuccess { status = null }
                                                    .onFailure { status = it.message ?: NoteArchive.ARCHIVE_LOCKED }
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
}
