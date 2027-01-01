package app.superbook.notes.ui.tags

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import app.superbook.notes.data.db.TagEntity
import app.superbook.notes.domain.TagNotes
import app.superbook.notes.ui.components.EmptyStateMotion
import app.superbook.notes.ui.components.GlassSurface
import app.superbook.notes.ui.components.SecondaryScaffold
import app.superbook.notes.ui.components.TagChip

@Composable
fun TagNotesScreen(
    container: AppContainer,
    tagId: String,
    onBack: () -> Unit,
    onOpen: (String) -> Unit,
) {
    val notebooks by container.repo.notebooks().collectAsState(initial = emptyList())
    val names = notebooks.associate { it.uuid to it.name }
    val sessionRev by container.session.revision.collectAsState()
    var tag by remember { mutableStateOf<TagEntity?>(null) }
    var notes by remember { mutableStateOf<List<NoteEntity>>(emptyList()) }
    var loaded by remember { mutableStateOf(false) }

    LaunchedEffect(tagId, sessionRev) {
        tag = container.repo.getTag(tagId)
        notes = container.repo.liveNotesForTag(tagId)
        loaded = true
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
            if (loaded && notes.isEmpty()) {
                EmptyStateMotion(TagNotes.EMPTY_TITLE, TagNotes.EMPTY_BODY, Modifier.weight(1f))
            } else {
                LazyColumn(
                    Modifier.weight(1f),
                    contentPadding = PaddingValues(vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(notes, key = { it.uuid }) { note ->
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
