package app.superbook.notes.ui.tags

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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import app.superbook.notes.AppContainer
import app.superbook.notes.data.db.NoteEntity
import app.superbook.notes.data.db.TagEntity
import app.superbook.notes.data.prefs.AppSettings
import app.superbook.notes.domain.AccessibilityCopy
import app.superbook.notes.domain.TagNotes
import app.superbook.notes.domain.TagNotesSearch
import app.superbook.notes.domain.TagNotesSort
import app.superbook.notes.domain.TagNotesSortNote
import app.superbook.notes.ui.components.EmptyStateMotion
import app.superbook.notes.ui.components.GlassSurface
import app.superbook.notes.ui.components.SearchBarField
import app.superbook.notes.ui.components.SecondaryScaffold
import app.superbook.notes.ui.components.TagChip
import kotlinx.coroutines.launch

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
    var tag by remember { mutableStateOf<TagEntity?>(null) }
    var notes by remember { mutableStateOf<List<NoteEntity>>(emptyList()) }
    var loaded by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var searchedNotes by remember { mutableStateOf(notes) }
    val searching = query.isNotBlank()
    val source = if (searching) searchedNotes else notes
    val visibleNotes = remember(source, sort) {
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
    val noSearchHits = searching && visibleNotes.isEmpty()

    LaunchedEffect(tagId, sessionRev) {
        tag = container.repo.getTag(tagId)
        notes = container.repo.liveNotesForTag(tagId)
        loaded = true
    }
    LaunchedEffect(query, notes, sessionRev, tagId) {
        searchedNotes = if (query.isBlank()) notes else container.repo.searchLiveNotesForTag(tagId, query)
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
                "这里只列出使用这个标签、且未归档、未删除的笔记。锁定笔记本未解锁时，不会显示其中的标题或正文。",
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
                        GlassSurface(
                            modifier = Modifier.fillMaxWidth(),
                            onClick = { onOpen(note.uuid) },
                        ) {
                            Column(Modifier.padding(16.dp)) {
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
