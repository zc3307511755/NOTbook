package app.superbook.notes.ui.recent

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.unit.dp
import app.superbook.notes.AppContainer
import app.superbook.notes.data.db.NoteEntity
import app.superbook.notes.data.prefs.AppSettings
import app.superbook.notes.domain.RecentOpenCandidate
import app.superbook.notes.domain.RecentOpenMath
import app.superbook.notes.ui.components.EmptyStateMotion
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
    val notebooks by container.repo.notebooks().collectAsState(initial = emptyList())
    val names = notebooks.associate { it.uuid to it.name }
    val sessionRev by container.session.revision.collectAsState()
    var notesById by remember { mutableStateOf<Map<String, NoteEntity>>(emptyMap()) }
    var previews by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(settings.recentOpens, sessionRev) {
        val loaded = mutableMapOf<String, NoteEntity>()
        settings.recentOpens.forEach { entry ->
            val note = container.repo.getNote(entry.uuid) ?: return@forEach
            loaded[note.uuid] = note
        }
        notesById = loaded
        previews = loaded.values.associate { note ->
            val locked = note.encrypted && (note.notebookUuid == null || !container.session.isNotebookUnlocked(note.notebookUuid))
            note.uuid to if (locked) "" else notePreview(container, note)
        }
    }

    val visible = RecentOpenMath.visible(settings.recentOpens) { uuid ->
        val note = notesById[uuid] ?: return@visible null
        val locked = note.encrypted && (note.notebookUuid == null || !container.session.isNotebookUnlocked(note.notebookUuid))
        RecentOpenCandidate(
            title = if (locked) "" else container.repo.displayTitle(note),
            locked = locked,
            deleted = note.deletedAt != null,
            archived = note.archivedAt != null,
        )
    }

    SecondaryScaffold(
        title = "最近打开",
        onBack = onBack,
        actions = {
            TextButton(onClick = onUnfinishedTodos) { Text("未完成待办") }
            if (settings.recentOpens.isNotEmpty()) {
                TextButton(onClick = { scope.launch { container.settings.clearRecentOpens() } }) {
                    Text("清除")
                }
            }
        },
    ) { padding ->
        if (visible.isEmpty()) {
            EmptyStateMotion("还没有最近打开的笔记", "打开一条笔记后，会出现在这里。最多保留 20 条。", Modifier.padding(padding))
        } else {
            LazyColumn(
                Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(visible, key = { it.uuid }) { item ->
                    val note = notesById[item.uuid] ?: return@items
                    if (item.locked) {
                        NoteCard(
                            note = note,
                            notebookName = names[note.notebookUuid],
                            title = RecentOpenMath.LOCKED_TITLE,
                            onOpen = onOpen,
                            snippet = "解锁笔记本后才能看到标题。",
                            container = container,
                        )
                    } else {
                        NoteCard(
                            note = note,
                            notebookName = names[note.notebookUuid],
                            title = item.title,
                            onOpen = onOpen,
                            snippet = previews[note.uuid],
                            container = container,
                        )
                    }
                }
            }
        }
    }
}
