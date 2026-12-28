package app.superbook.notes.ui.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.superbook.notes.AppContainer
import app.superbook.notes.data.db.NoteEntity
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun TimelineScreen(container: AppContainer, onOpen: (String) -> Unit) {
    val notes by container.repo.observeTimeline().collectAsState(initial = emptyList())
    val notebooks by container.repo.notebooks().collectAsState(initial = emptyList())
    val names = notebooks.associate { it.uuid to it.name }
    if (notes.isEmpty()) {
        Column(Modifier.fillMaxSize().padding(32.dp), verticalArrangement = Arrangement.Center) {
            Text("还没有笔记", style = MaterialTheme.typography.titleLarge)
            Text("点右下角「写」开始记录。", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        return
    }
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        items(notes, key = { it.uuid }) { note ->
            NoteCard(note, names[note.notebookUuid], container.repo.displayTitle(note), onOpen)
        }
    }
}

@Composable
fun NoteCard(note: NoteEntity, notebookName: String?, title: String, onOpen: (String) -> Unit) {
    val fmt = SimpleDateFormat("M月d日 HH:mm", Locale.CHINA)
    Card(Modifier.fillMaxWidth().clickable { onOpen(note.uuid) }) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (note.pinnedAt != null) Icon(Icons.Filled.PushPin, contentDescription = "置顶", tint = MaterialTheme.colorScheme.secondary)
            }
            Text(
                listOfNotNull(notebookName, fmt.format(Date(note.updatedAt)), if (note.attachmentCount > 0) "${note.attachmentCount} 个附件" else null).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
