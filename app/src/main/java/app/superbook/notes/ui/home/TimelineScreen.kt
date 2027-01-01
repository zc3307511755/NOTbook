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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.superbook.notes.AppContainer
import app.superbook.notes.data.db.NoteEntity
import app.superbook.notes.ui.components.EmptyStateMotion
import app.superbook.notes.ui.components.PaperCard
import app.superbook.notes.ui.components.SkeletonNoteList
import app.superbook.notes.ui.components.luminance
import app.superbook.notes.ui.theme.Papers
import coil.compose.AsyncImage
import coil.request.ImageRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

internal data class TimelineSection(val label: String, val notes: List<NoteEntity>)

internal fun timelineDateLabel(
    millis: Long,
    zone: TimeZone = TimeZone.getDefault(),
    locale: Locale = Locale.CHINA,
): String {
    val day = SimpleDateFormat("M月d日", locale).apply { timeZone = zone }
    val week = SimpleDateFormat("EEEE", locale).apply { timeZone = zone }
    val date = Date(millis)
    return "${day.format(date)} · ${week.format(date)}"
}

internal fun groupTimelineNotes(
    notes: List<NoteEntity>,
    zone: TimeZone = TimeZone.getDefault(),
): List<TimelineSection> {
    val pinned = notes.filter { it.pinnedAt != null }
    val rest = notes.filter { it.pinnedAt == null }
    val sections = mutableListOf<TimelineSection>()
    if (pinned.isNotEmpty()) sections += TimelineSection("置顶", pinned)
    val grouped = linkedMapOf<String, MutableList<NoteEntity>>()
    rest.forEach { note ->
        val key = timelineDateLabel(note.updatedAt, zone)
        grouped.getOrPut(key) { mutableListOf() }.add(note)
    }
    grouped.forEach { (label, list) -> sections += TimelineSection(label, list) }
    return sections
}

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
    var reminders by remember { mutableStateOf(emptySet<String>()) }
    var refreshing by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    suspend fun reload() {
        val loaded = container.repo.observeTimeline().first()
        notes = loaded
        notebooks = container.repo.notebooks().first().associate { it.uuid to it.name }
        previews = loaded.associate { note -> note.uuid to notePreview(container, note) }
        reminders = container.repo.enabledReminders().mapNotNull { it.noteUuid }.toSet()
    }

    LaunchedEffect(Unit) {
        container.repo.notebooks().collect { list ->
            notebooks = list.associate { it.uuid to it.name }
        }
    }
    LaunchedEffect(Unit) {
        container.repo.observeTimeline().collect { loaded ->
            notes = loaded
            previews = loaded.associate { note -> note.uuid to notePreview(container, note) }
            reminders = container.repo.enabledReminders().mapNotNull { it.noteUuid }.toSet()
        }
    }

    val current = notes
    when {
        current == null -> SkeletonNoteList(Modifier.fillMaxSize())
        current.isEmpty() -> EmptyStateMotion("还没有笔记", "点右下角按钮开始记录。", Modifier.fillMaxSize())
        else -> PullToRefreshBox(
            isRefreshing = refreshing,
            onRefresh = {
                scope.launch {
                    refreshing = true
                    try {
                        reload()
                    } finally {
                        refreshing = false
                    }
                }
            },
            modifier = Modifier.fillMaxSize(),
        ) {
            val sections = remember(current) { groupTimelineNotes(current) }
            LazyColumn(
                contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 10.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                sections.forEach { section ->
                    item(key = "header-${section.label}") {
                        Text(
                            section.label,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 15.sp),
                            modifier = Modifier.padding(start = 4.dp, top = 8.dp, bottom = 2.dp),
                        )
                    }
                    items(section.notes, key = { it.uuid }) { note ->
                        NoteCard(
                            note = note,
                            notebookName = notebooks[note.notebookUuid],
                            title = container.repo.displayTitle(note),
                            onOpen = onOpen,
                            snippet = previews[note.uuid],
                            container = container,
                            hasReminder = note.uuid in reminders,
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
    container: AppContainer? = null,
    hasReminder: Boolean = false,
    sharedTransitionScope: SharedTransitionScope? = null,
    animatedVisibilityScope: AnimatedVisibilityScope? = null,
) {
    val timeFmt = SimpleDateFormat("HH:mm", Locale.CHINA)
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val paper = Papers.background(note.paperId, dark)
    val context = LocalContext.current
    var thumb by remember(note.uuid, note.backgroundPath, note.updatedAt) { mutableStateOf<File?>(null) }
    LaunchedEffect(note.uuid, note.backgroundPath, note.notebookUuid, note.updatedAt, container) {
        val path = note.backgroundPath
        val files = container?.files
        thumb = if (path.isNullOrBlank() || files == null) {
            null
        } else {
            runCatching {
                withContext(Dispatchers.IO) {
                    val key = note.notebookUuid?.let { container.session.notebookKey(it) }
                    files.readableNoteBackground(path, key, "thumb-${note.uuid}-${note.updatedAt}")
                }
            }.getOrNull()?.takeIf { it.exists() }
        }
    }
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
    val cardColor = if (dark) paper else paper
    PaperCard(
        modifier = Modifier.fillMaxWidth().then(shared),
        color = cardColor,
        onClick = { onOpen(note.uuid) },
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 16.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        title,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (note.favoritedAt != null) {
                        Text("★", color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(start = 8.dp))
                    }
                    if (note.pinnedAt != null) {
                        Icon(
                            Icons.Filled.PushPin,
                            contentDescription = "置顶",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = 8.dp).size(16.dp),
                        )
                    }
                }
                Text(
                    listOfNotNull(
                        timeFmt.format(Date(note.updatedAt)),
                        notebookName,
                        if (note.attachmentCount > 0) "${note.attachmentCount} 个附件" else null,
                        if (hasReminder) "有提醒" else null,
                    ).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
                if (!snippet.isNullOrBlank()) {
                    Text(
                        snippet,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
            }
            val image = thumb
            if (image != null) {
                AsyncImage(
                    model = ImageRequest.Builder(context)
                        .data(image)
                        .memoryCacheKey("${image.absolutePath}-${note.updatedAt}")
                        .diskCacheKey("${image.absolutePath}-${note.updatedAt}")
                        .build(),
                    contentDescription = "笔记背景",
                    modifier = Modifier
                        .padding(start = 12.dp)
                        .size(56.dp)
                        .clip(RoundedCornerShape(12.dp)),
                    contentScale = ContentScale.Crop,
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
