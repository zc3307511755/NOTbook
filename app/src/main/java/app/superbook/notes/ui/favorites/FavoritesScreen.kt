package app.superbook.notes.ui.favorites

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
import app.superbook.notes.data.prefs.AppSettings
import app.superbook.notes.domain.AccessibilityCopy
import app.superbook.notes.domain.BatchUnfavorite
import app.superbook.notes.domain.FavoriteExport
import app.superbook.notes.domain.FavoriteSearch
import app.superbook.notes.domain.FavoriteSort
import app.superbook.notes.domain.FavoriteSortNote
import app.superbook.notes.ui.components.EmptyStateMotion
import app.superbook.notes.ui.components.SearchBarField
import app.superbook.notes.ui.components.SecondaryScaffold
import app.superbook.notes.ui.home.NoteCard
import app.superbook.notes.ui.home.notePreview
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(androidx.compose.animation.ExperimentalSharedTransitionApi::class)
@Composable
fun FavoritesScreen(container: AppContainer, onBack: () -> Unit, onOpen: (String) -> Unit) {
    val notes by container.repo.observeFavorites().collectAsState(initial = emptyList())
    val notebooks by container.repo.notebooks().collectAsState(initial = emptyList())
    val settings by container.settings.settings.collectAsState(initial = AppSettings())
    val sessionRev by container.session.revision.collectAsState()
    val names = notebooks.associate { it.uuid to it.name }
    val sort = FavoriteSort.normalize(settings.favoritesSort)
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var previews by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var todoProgress by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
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
        val arranged = FavoriteSort.arrange(
            source.map { note ->
                FavoriteSortNote(
                    uuid = note.uuid,
                    title = container.repo.displayTitle(note),
                    createdAt = note.createdAt,
                    updatedAt = note.updatedAt,
                    favoritedAt = note.favoritedAt,
                )
            },
            sort,
        )
        val byId = source.associateBy { it.uuid }
        arranged.mapNotNull { byId[it.uuid] }
    }
    val visibleIds = visibleNotes.map { it.uuid }
    val selectableIds = BatchUnfavorite.selectableIds(visibleIds, lockedIds)
    val selecting = selectedIds.isNotEmpty()
    val noSearchHits = searching && visibleNotes.isEmpty()

    val exportSaver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(FavoriteExport.MIME)) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                FavoriteExport.refuseIfAppLocked(
                    container.settings.lockEnabled(),
                    container.session.appUnlocked,
                )?.let { error(it) }
                val plan = container.repo.favoriteExportPlan()
                if (plan.items.isEmpty()) error(FavoriteExport.EMPTY)
                val markdown = FavoriteExport.markdown(plan.items)
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(markdown.toByteArray(Charsets.UTF_8))
                    } ?: error(FavoriteExport.WRITE_FAILED)
                }
                plan
            }.onSuccess { plan ->
                statusError = false
                status = FavoriteExport.resultMessage(plan.exported, plan.skippedLocked)
            }.onFailure {
                statusError = true
                status = it.message ?: "无法导出收藏"
            }
        }
    }

    LaunchedEffect(notes, sessionRev) {
        lockedIds = notes.filter { container.repo.isNoteLocked(it) }.map { it.uuid }.toSet()
        previews = notes.associate { it.uuid to notePreview(container, it) }
        todoProgress = notes.mapNotNull { note ->
            app.superbook.notes.ui.home.noteTodoProgress(container, note)?.let { note.uuid to it }
        }.toMap()
    }
    LaunchedEffect(query, notes, sessionRev) {
        searchedNotes = if (query.isBlank()) notes else container.repo.searchFavorites(query)
    }
    LaunchedEffect(visibleIds, lockedIds) {
        selectedIds = BatchUnfavorite.pruneSelection(selectedIds, visibleIds, lockedIds)
    }

    SecondaryScaffold(title = "收藏", onBack = onBack) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            SearchBarField(
                value = query,
                onValueChange = { query = it },
                placeholder = FavoriteSearch.PLACEHOLDER,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
            if (searching) {
                TextButton(onClick = { query = "" }, modifier = Modifier.padding(horizontal = 8.dp)) {
                    Text(FavoriteSearch.CLEAR)
                }
            }
            Row(
                Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                listOf(FavoriteSort.DEFAULT, FavoriteSort.UPDATED, FavoriteSort.CREATED, FavoriteSort.TITLE).forEach { mode ->
                    val selectedSort = sort == mode
                    val label = FavoriteSort.label(mode)
                    FilterChip(
                        selected = selectedSort,
                        onClick = { scope.launch { container.settings.setFavoritesSort(mode) } },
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
            Row(Modifier.padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (notes.isNotEmpty()) {
                    TextButton(onClick = {
                        selectedIds = if (selecting) emptySet() else selectableIds.toSet()
                    }) { Text(if (selecting) BatchUnfavorite.CLEAR_SELECTION else BatchUnfavorite.SELECT_ALL) }
                    TextButton(onClick = {
                        scope.launch {
                            if (selectedIds.isEmpty()) {
                                statusError = true
                                status = BatchUnfavorite.NONE_SELECTED
                                return@launch
                            }
                            val ids = selectedIds.toList()
                            runCatching { container.repo.unfavoriteSelected(ids) }
                                .onSuccess { result ->
                                    selectedIds = emptySet()
                                    statusError = result.unfavoritedCount == 0
                                    status = BatchUnfavorite.successMessage(result)
                                }
                                .onFailure {
                                    statusError = true
                                    status = it.message ?: "无法取消收藏"
                                }
                        }
                    }) { Text(BatchUnfavorite.ACTION) }
                }
                TextButton(onClick = {
                    scope.launch {
                        FavoriteExport.refuseIfAppLocked(
                            container.settings.lockEnabled(),
                            container.session.appUnlocked,
                        )?.let { message ->
                            statusError = true
                            status = message
                            return@launch
                        }
                        val plan = container.repo.favoriteExportPlan()
                        if (plan.items.isEmpty()) {
                            statusError = true
                            status = FavoriteExport.EMPTY
                        } else {
                            exportPreview = FavoriteExport.confirmBody(plan.exported, plan.skippedLocked)
                            exportConfirm = true
                        }
                    }
                }) { Text(FavoriteExport.ACTION) }
            }
            Text(
                FavoriteExport.notice(),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp),
            )
            if (status != null) {
                Text(
                    status!!,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                    color = if (statusError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (notes.isEmpty() && !searching) {
                EmptyStateMotion("还没有收藏", "打开笔记后，可在更多菜单里收藏。收藏和置顶互不影响。", Modifier.weight(1f))
            } else if (noSearchHits) {
                Column(Modifier.weight(1f).fillMaxWidth()) {
                    EmptyStateMotion(FavoriteSearch.EMPTY_TITLE, FavoriteSearch.EMPTY_BODY, Modifier.weight(1f))
                    TextButton(
                        onClick = { query = "" },
                        modifier = Modifier.align(Alignment.CenterHorizontally).padding(bottom = 16.dp),
                    ) { Text(FavoriteSearch.CLEAR) }
                }
            } else {
                LazyColumn(
                    Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(visibleNotes, key = { it.uuid }) { note: NoteEntity ->
                        val locked = note.uuid in lockedIds
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                checked = note.uuid in selectedIds,
                                onCheckedChange = { checked ->
                                    if (locked) {
                                        statusError = true
                                        status = BatchUnfavorite.LOCKED_HINT
                                    } else {
                                        selectedIds = if (checked) selectedIds + note.uuid else selectedIds - note.uuid
                                    }
                                },
                                enabled = !locked,
                            )
                            Column(Modifier.weight(1f)) {
                                NoteCard(
                                    note = note,
                                    notebookName = names[note.notebookUuid],
                                    title = container.repo.displayTitle(note),
                                    onOpen = onOpen,
                                    snippet = previews[note.uuid],
                                    container = container,
                                    todoProgress = todoProgress[note.uuid],
                                    selected = note.uuid in selectedIds,
                                    selecting = selecting,
                                )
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
            title = { Text(FavoriteExport.ACTION) },
            text = { Text(exportPreview) },
            confirmButton = {
                TextButton(onClick = {
                    exportConfirm = false
                    exportSaver.launch(FavoriteExport.FILE_NAME)
                }) { Text(FavoriteExport.CONFIRM) }
            },
            dismissButton = { TextButton(onClick = { exportConfirm = false }) { Text("取消") } },
        )
    }
}
