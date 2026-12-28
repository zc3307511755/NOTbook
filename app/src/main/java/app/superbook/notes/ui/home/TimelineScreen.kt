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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
            Text("点右下角按钮开始记录。", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        return
    }
    LazyColumn(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface,
            ) {
                Column {
                    notes.forEachIndexed { index, note ->
                        NoteRow(
                            note,
                            names[note.notebookUuid],
                            container.repo.displayTitle(note),
                            onOpen,
                        )
                        if (index < notes.lastIndex) {
                            HorizontalDivider(
                                modifier = Modifier.padding(start = 16.dp),
                                color = MaterialTheme.colorScheme.outlineVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NoteRow(note: NoteEntity, notebookName: String?, title: String, onOpen: (String) -> Unit, snippet: String? = null) {
    val fmt = SimpleDateFormat("M月d日 HH:mm", Locale.CHINA)
    Column(
        Modifier
            .fillMaxWidth()
            .clickable { onOpen(note.uuid) }
            .padding(horizontal = 16.dp, vertical = 14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                title,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (note.pinnedAt != null) {
                Icon(
                    Icons.Filled.PushPin,
                    contentDescription = "置顶",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(start = 8.dp),
                )
            }
        }
        Text(
            listOfNotNull(
                notebookName,
                fmt.format(Date(note.updatedAt)),
                if (note.attachmentCount > 0) "${note.attachmentCount} 个附件" else null,
            ).joinToString(" · "),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 4.dp),
        )
        if (!snippet.isNullOrBlank()) {
            Text(
                snippet,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}

@Composable
fun NoteCard(note: NoteEntity, notebookName: String?, title: String, onOpen: (String) -> Unit, snippet: String? = null) {
    NoteRow(note, notebookName, title, onOpen, snippet)
}