package app.superbook.notes.ui.home

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.superbook.notes.AppContainer
import app.superbook.notes.data.db.NoteEntity
import app.superbook.notes.ui.components.EmptyStateMotion
import app.superbook.notes.ui.components.GlassSurface
import app.superbook.notes.ui.components.SearchBarField
import app.superbook.notes.ui.components.SkeletonNoteList
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalSharedTransitionApi::class)
@Composable
fun TimelineScreen(
    container: AppContainer,
    onOpen: (String) -> Unit,
    onSearch: () -> Unit = {},
    sharedTransitionScope: SharedTransitionScope? = null,
    animatedVisibilityScope: AnimatedVisibilityScope? = null,
) {
    var notes by remember { mutableStateOf<List<NoteEntity>?>(null) }
    var notebooks by remember { mutableStateOf(emptyMap<String, String>()) }
    var previews by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var refreshing by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    suspend fun reload() {
        val loaded = container.repo.observeTimeline().first()
        notes = loaded
        notebooks = container.repo.notebooks().first().associate { it.uuid to it.name }
        previews = loaded.associate { note -> note.uuid to notePreview(container, note) }
    }

    LaunchedEffect(Unit) {
        container.repo.observeTimeline().collect { loaded ->
            notes = loaded
            notebooks = container.repo.notebooks().first().associate { it.uuid to it.name }
            previews = loaded.associate { note -> note.uuid to notePreview(container, note) }
        }
    }

    Column(Modifier.fillMaxSize()) {
        SearchBarField(value = "", onValueChange = {}, readOnly = true, onClick = onSearch)
        val current = notes
        when {
            current == null -> SkeletonNoteList(Modifier.fillMaxSize())
            current.isEmpty() -> EmptyStateMotion("还没有笔记", "点右下角按钮开始记录。", Modifier.fillMaxSize())
            else -> PullToRefreshBox(
                isRefreshing = refreshing,
                onRefresh = {
                    scope.launch {
                        refreshing = true
                        reload()
                        refreshing = false
                    }
                },
                modifier = Modifier.fillMaxSize(),
            ) {
                LazyColumn(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(current, key = { it.uuid }) { note ->
                        NoteCard(
                            note = note,
                            notebookName = notebooks[note.notebookUuid],
                            title = container.repo.displayTitle(note),
                            onOpen = onOpen,
                            snippet = previews[note.uuid],
                            sharedTransitionScope = sharedTransitionScope,
                            animatedVisibilityScope = animatedVisibilityScope,
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun NoteCard(
    note: NoteEntity,
    notebookName: String?,
    title: String,
    onOpen: (String) -> Unit,
    snippet: String? = null,
    sharedTransitionScope: SharedTransitionScope? = null,
    animatedVisibilityScope: AnimatedVisibilityScope? = null,
) {
    val fmt = SimpleDateFormat("M月d日 HH:mm", Locale.CHINA)
    val shared = if (sharedTransitionScope != null && animatedVisibilityScope != null) {
        with(sharedTransitionScope) {
            Modifier.sharedElement(
                rememberSharedContentState(key = "note-${note.uuid}"),
                animatedVisibilityScope,
            )
        }
    } else {
        Modifier
    }
    GlassSurface(
        modifier = Modifier.fillMaxWidth().then(shared),
        onClick = { onOpen(note.uuid) },
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp)) {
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
}

internal suspend fun notePreview(container: AppContainer, note: NoteEntity): String {
    val text = runCatching { container.repo.decodeDocument(note).plainText() }.getOrDefault("")
    val rest = text.lineSequence().drop(1).joinToString(" ").trim()
    return rest.ifBlank { text.lineSequence().firstOrNull().orEmpty() }.take(60)
}
