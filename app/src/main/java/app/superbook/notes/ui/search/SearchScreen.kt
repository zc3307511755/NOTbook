package app.superbook.notes.ui.search

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.superbook.notes.AppContainer
import app.superbook.notes.data.db.NoteEntity
import app.superbook.notes.ui.components.EmptyStateMotion
import app.superbook.notes.ui.components.SearchBarField
import app.superbook.notes.ui.components.SkeletonNoteList
import app.superbook.notes.ui.home.NoteCard
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class, androidx.compose.animation.ExperimentalSharedTransitionApi::class)
@Composable
fun SearchScreen(container: AppContainer, onBack: () -> Unit, onOpen: (String, String) -> Unit) {
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<NoteEntity>>(emptyList()) }
    var searched by remember { mutableStateOf(false) }
    var searching by remember { mutableStateOf(false) }
    var snippets by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var reminders by remember { mutableStateOf(emptySet<String>()) }
    val notebooks by container.repo.notebooks().collectAsState(initial = emptyList())
    val names = notebooks.associate { it.uuid to it.name }
    LaunchedEffect(query) {
        searched = false
        if (query.isBlank()) {
            results = emptyList()
            snippets = emptyMap()
            searching = false
            return@LaunchedEffect
        }
        searching = true
        delay(200)
        results = container.repo.search(query)
        snippets = results.associate { note ->
            val body = runCatching { container.repo.decodeDocument(note).plainText() }.getOrDefault("")
            note.uuid to body.replace('\n', ' ').trim().take(80)
        }
        reminders = container.repo.enabledReminders().mapNotNull { it.noteUuid }.toSet()
        searching = false
        searched = true
    }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("搜索") },
                navigationIcon = { TextButton(onClick = onBack) { Text("返回") } },
            )
        }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(16.dp)) {
            SearchBarField(
                value = query,
                onValueChange = { query = it },
                placeholder = "标题、正文或笔记本",
            )
            when {
                query.isBlank() -> EmptyStateMotion(
                    "搜索笔记",
                    "输入标题、正文或笔记本名称",
                    Modifier.weight(1f),
                )
                searching -> SkeletonNoteList(Modifier.weight(1f).padding(top = 8.dp))
                searched && results.isEmpty() -> EmptyStateMotion(
                    "没有找到「$query」",
                    "换个词再试试。",
                    Modifier.weight(1f),
                )
                else -> LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(results, key = { it.uuid }) { note ->
                        NoteCard(
                            note = note,
                            notebookName = names[note.notebookUuid],
                            title = container.repo.displayTitle(note),
                            onOpen = { id -> onOpen(id, query) },
                            snippet = snippets[note.uuid],
                            container = container,
                            hasReminder = note.uuid in reminders,
                        )
                    }
                }
            }
        }
    }
}
