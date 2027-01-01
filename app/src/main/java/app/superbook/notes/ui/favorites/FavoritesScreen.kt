package app.superbook.notes.ui.favorites

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import app.superbook.notes.ui.components.EmptyStateMotion
import app.superbook.notes.ui.components.SecondaryScaffold
import app.superbook.notes.ui.home.NoteCard
import app.superbook.notes.ui.home.notePreview

@OptIn(androidx.compose.animation.ExperimentalSharedTransitionApi::class)
@Composable
fun FavoritesScreen(container: AppContainer, onBack: () -> Unit, onOpen: (String) -> Unit) {
    val notes by container.repo.observeFavorites().collectAsState(initial = emptyList())
    val notebooks by container.repo.notebooks().collectAsState(initial = emptyList())
    val names = notebooks.associate { it.uuid to it.name }
    var previews by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var todoProgress by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    LaunchedEffect(notes) {
        previews = notes.associate { it.uuid to notePreview(container, it) }
        todoProgress = notes.mapNotNull { note ->
            app.superbook.notes.ui.home.noteTodoProgress(container, note)?.let { note.uuid to it }
        }.toMap()
    }
    SecondaryScaffold(title = "收藏", onBack = onBack) { padding ->
        if (notes.isEmpty()) {
            EmptyStateMotion("还没有收藏", "打开笔记后，可在更多菜单里收藏。收藏和置顶互不影响。", Modifier.padding(padding))
        } else {
            LazyColumn(
                Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(notes, key = { it.uuid }) { note ->
                    NoteCard(
                        note = note,
                        notebookName = names[note.notebookUuid],
                        title = container.repo.displayTitle(note),
                        onOpen = onOpen,
                        snippet = previews[note.uuid],
                        container = container,
                        todoProgress = todoProgress[note.uuid],
                    )
                }
            }
        }
    }
}
