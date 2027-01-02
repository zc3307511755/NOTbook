package app.superbook.notes.ui.todos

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
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.superbook.notes.AppContainer
import app.superbook.notes.data.prefs.AppSettings
import app.superbook.notes.domain.AccessibilityCopy
import app.superbook.notes.domain.UnfinishedTodoItem
import app.superbook.notes.domain.UnfinishedTodoSearch
import app.superbook.notes.domain.UnfinishedTodoSort
import app.superbook.notes.domain.UnfinishedTodos
import app.superbook.notes.ui.components.EmptyStateMotion
import app.superbook.notes.ui.components.GlassSurface
import app.superbook.notes.ui.components.SearchBarField
import app.superbook.notes.ui.components.SecondaryScaffold
import androidx.compose.runtime.DisposableEffect
import kotlinx.coroutines.launch

@Composable
fun UnfinishedTodosScreen(container: AppContainer, onBack: () -> Unit, onOpen: (String) -> Unit) {
    val sessionRev by container.session.revision.collectAsState()
    val settings by container.settings.settings.collectAsState(initial = AppSettings())
    val sort = UnfinishedTodoSort.normalize(settings.unfinishedTodoSort)
    val scope = rememberCoroutineScope()
    var items by remember { mutableStateOf<List<UnfinishedTodoItem>>(emptyList()) }
    var lockedLive by remember { mutableIntStateOf(0) }
    var resumeTick by remember { mutableIntStateOf(0) }
    var query by remember { mutableStateOf("") }
    val lifecycleOwner = LocalLifecycleOwner.current
    val searching = query.isNotBlank()
    val filteredItems = UnfinishedTodoSearch.filter(items, query)
    val visibleItems = remember(filteredItems, sort) {
        UnfinishedTodoSort.arrange(filteredItems, sort)
    }
    val noSearchHits = searching && visibleItems.isEmpty() && items.isNotEmpty()

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) resumeTick++
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(sessionRev, resumeTick) {
        items = container.repo.unfinishedTodos()
        lockedLive = container.repo.lockedLiveNoteCount()
    }

    SecondaryScaffold(title = UnfinishedTodos.TITLE, onBack = onBack) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            Text(
                "这里只列出还留在本机、并且至少有一项未勾选待办的笔记。归档和回收站里的笔记不会出现。",
                modifier = Modifier.padding(16.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (lockedLive > 0) {
                Text(
                    UnfinishedTodos.SKIPPED_LOCKED,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (items.isNotEmpty() || searching) {
                SearchBarField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = UnfinishedTodoSearch.PLACEHOLDER,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
                if (searching) {
                    TextButton(onClick = { query = "" }, modifier = Modifier.padding(horizontal = 8.dp)) {
                        Text(UnfinishedTodoSearch.CLEAR)
                    }
                }
                Row(
                    Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    listOf(UnfinishedTodoSort.UPDATED, UnfinishedTodoSort.TITLE, UnfinishedTodoSort.UNCHECKED).forEach { mode ->
                        val selectedSort = sort == mode
                        val label = UnfinishedTodoSort.label(mode)
                        FilterChip(
                            selected = selectedSort,
                            onClick = { scope.launch { container.settings.setUnfinishedTodoSort(mode) } },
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
            if (items.isEmpty() && !searching) {
                EmptyStateMotion(UnfinishedTodos.EMPTY_TITLE, UnfinishedTodos.EMPTY_BODY, Modifier.weight(1f))
            } else if (noSearchHits) {
                Column(Modifier.weight(1f).fillMaxWidth()) {
                    EmptyStateMotion(UnfinishedTodoSearch.EMPTY_TITLE, UnfinishedTodoSearch.EMPTY_BODY, Modifier.weight(1f))
                    TextButton(
                        onClick = { query = "" },
                        modifier = Modifier.align(Alignment.CenterHorizontally).padding(bottom = 16.dp),
                    ) { Text(UnfinishedTodoSearch.CLEAR) }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(visibleItems, key = { it.uuid }) { item ->
                        GlassSurface(
                            modifier = Modifier.fillMaxWidth(),
                            onClick = { onOpen(item.uuid) },
                        ) {
                            Column(Modifier.padding(16.dp)) {
                                Text(item.title, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "${item.notebookName} · ${UnfinishedTodos.uncheckedLabel(item.unchecked)}",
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
