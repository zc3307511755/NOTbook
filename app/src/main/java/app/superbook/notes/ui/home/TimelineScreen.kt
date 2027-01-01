package app.superbook.notes.ui.home

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.superbook.notes.domain.ListDensity
import app.superbook.notes.domain.ListTextSize
import app.superbook.notes.ui.search.highlightedText
import app.superbook.notes.ui.theme.LocalListDensity
import app.superbook.notes.ui.theme.LocalListTextSize
import app.superbook.notes.ui.components.TagChip
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import app.superbook.notes.AppContainer
import app.superbook.notes.data.db.NoteEntity
import app.superbook.notes.data.db.NotebookEntity
import app.superbook.notes.data.prefs.AppSettings
import app.superbook.notes.domain.AccessibilityCopy
import app.superbook.notes.domain.TimelineChip
import app.superbook.notes.domain.TimelineSort
import androidx.compose.runtime.collectAsState
import app.superbook.notes.domain.TimelineFilterMath
import app.superbook.notes.domain.TimelineFilterNote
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
    sort: String = app.superbook.notes.domain.TimelineSort.UPDATED,
    titles: Map<String, String> = emptyMap(),
): List<TimelineSection> {
    val arranged = app.superbook.notes.domain.TimelineSort.arrange(
        notes.map { note ->
            app.superbook.notes.domain.TimelineSortNote(
                uuid = note.uuid,
                title = titles[note.uuid] ?: note.title,
                createdAt = note.createdAt,
                updatedAt = note.updatedAt,
                pinnedAt = note.pinnedAt,
            )
        },
        sort,
    )
    val byId = notes.associateBy { it.uuid }
    val ordered = arranged.mapNotNull { byId[it.uuid] }
    val pinned = ordered.filter { it.pinnedAt != null }
    val rest = ordered.filter { it.pinnedAt == null }
    val sections = mutableListOf<TimelineSection>()
    if (pinned.isNotEmpty()) sections += TimelineSection("置顶", pinned)
    if (!app.superbook.notes.domain.TimelineSort.usesDateGroups(sort)) {
        if (rest.isNotEmpty()) sections += TimelineSection("按标题", rest)
        return sections
    }
    val grouped = linkedMapOf<String, MutableList<NoteEntity>>()
    rest.forEach { note ->
        val stamp = if (app.superbook.notes.domain.TimelineSort.normalize(sort) == app.superbook.notes.domain.TimelineSort.CREATED) {
            note.createdAt
        } else {
            note.updatedAt
        }
        val key = timelineDateLabel(stamp, zone)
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
    var notebookList by remember { mutableStateOf<List<NotebookEntity>>(emptyList()) }
    var previews by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var todoProgress by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var reminders by remember { mutableStateOf(emptySet<String>()) }
    var refreshing by remember { mutableStateOf(false) }
    var chip by remember { mutableStateOf(TimelineChip.ALL) }
    var selecting by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf(setOf<String>()) }
    var pendingDelete by remember { mutableStateOf<List<String>?>(null) }
    var pendingArchive by remember { mutableStateOf<List<String>?>(null) }
    var tagging by remember { mutableStateOf(false) }
    var existingTags by remember { mutableStateOf<List<String>>(emptyList()) }
    var moving by remember { mutableStateOf(false) }
    val snackbar = rememberNoteSnackbar()
    val selectedExport = rememberSelectedNotesExport(container, snackbar) {
        selecting = false
        selected = emptySet()
    }
    val scope = rememberCoroutineScope()
    val settings by container.settings.settings.collectAsState(initial = AppSettings())
    val sort = TimelineSort.normalize(settings.timelineSort)

    suspend fun reload() {
        val loaded = container.repo.observeTimeline().first()
        notes = loaded
        val books = container.repo.notebooks().first()
        notebookList = books
        notebooks = books.associate { it.uuid to it.name }
        previews = loaded.associate { note -> note.uuid to notePreview(container, note) }
        todoProgress = loaded.mapNotNull { note -> noteTodoProgress(container, note)?.let { note.uuid to it } }.toMap()
        reminders = container.repo.enabledReminders().mapNotNull { it.noteUuid }.toSet()
    }

    LaunchedEffect(Unit) {
        container.repo.notebooks().collect { list ->
            notebookList = list
            notebooks = list.associate { it.uuid to it.name }
        }
    }
    LaunchedEffect(Unit) {
        container.repo.observeTimeline().collect { loaded ->
            notes = loaded
            previews = loaded.associate { note -> note.uuid to notePreview(container, note) }
            todoProgress = loaded.mapNotNull { note -> noteTodoProgress(container, note)?.let { note.uuid to it } }.toMap()
            reminders = container.repo.enabledReminders().mapNotNull { it.noteUuid }.toSet()
        }
    }

    val current = notes
    val filtered = current?.filter { note ->
        TimelineFilterMath.matches(
            TimelineFilterNote(note.uuid, note.notebookUuid, notebooks[note.notebookUuid], visible = true),
            chip,
        )
    }
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            Row(
                Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                TimelineChip.entries.forEach { item ->
                    val selected = chip == item
                    FilterChip(
                        selected = selected,
                        onClick = { chip = item },
                        label = {
                            Text(
                                if (selected) "${AccessibilityCopy.selectedCue()} ${item.label}" else item.label,
                            )
                        },
                        leadingIcon = if (selected) {
                            { Icon(Icons.Filled.Check, contentDescription = null) }
                        } else {
                            null
                        },
                        modifier = Modifier.semantics {
                            contentDescription = AccessibilityCopy.chipContentDescription(item.label, selected)
                            stateDescription = if (selected) "已选中" else "未选中"
                        },
                    )
                }
            }
            Row(
                Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                listOf(TimelineSort.UPDATED, TimelineSort.CREATED, TimelineSort.TITLE).forEach { mode ->
                    val selectedSort = sort == mode
                    val label = TimelineSort.label(mode)
                    FilterChip(
                        selected = selectedSort,
                        onClick = { scope.launch { container.settings.setTimelineSort(mode) } },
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
            if (selecting) {
                MultiSelectBar(
                    count = selected.size,
                    onPin = {
                        scope.launch {
                            val chosen = filtered.orEmpty().filter { it.uuid in selected }
                            val pin = chosen.any { it.pinnedAt == null }
                            chosen.forEach { container.repo.pin(it.uuid, pin) }
                            selecting = false
                            selected = emptySet()
                        }
                    },
                    onFavorite = {
                        scope.launch {
                            favoriteSelected(container, selected.toList(), snackbar)
                            selecting = false
                            selected = emptySet()
                        }
                    },
                    onTag = {
                        scope.launch {
                            existingTags = container.repo.visibleTags().map { it.name }
                            tagging = true
                        }
                    },
                    onMove = { moving = true },
                    onArchive = { pendingArchive = selected.toList() },
                    onMerge = {
                        scope.launch {
                            val titles = filtered.orEmpty().associate { it.uuid to container.repo.displayTitle(it) }
                            val listOrder = groupTimelineNotes(filtered.orEmpty(), sort = sort, titles = titles)
                                .flatMap { section -> section.notes.map { it.uuid } }
                            val ordered = app.superbook.notes.domain.NoteMerge.orderedSelection(listOrder, selected)
                            if (ordered.size < 2) {
                                snackbar.showSnackbar(app.superbook.notes.domain.NoteMerge.NEED_TWO)
                                return@launch
                            }
                            runCatching { container.repo.mergeNotes(ordered) }
                                .onSuccess { merged ->
                                    selecting = false
                                    selected = emptySet()
                                    onOpen(merged.uuid)
                                }
                                .onFailure { snackbar.showSnackbar(it.message ?: "无法合并笔记") }
                        }
                    },
                    onExport = { selectedExport.start(selected.toList()) },
                    onDelete = { pendingDelete = selected.toList() },
                    onCancel = {
                        selecting = false
                        selected = emptySet()
                    },
                )
            }
            when {
                current == null -> SkeletonNoteList(Modifier.fillMaxSize())
                current.isEmpty() -> EmptyStateMotion("还没有笔记", "点右下角按钮开始记录。", Modifier.fillMaxSize())
                filtered.isNullOrEmpty() -> EmptyStateMotion("没有符合筛选的笔记", "换一个分类再试试。锁定的笔记本不会出现在这里。", Modifier.fillMaxSize())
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
                    val titles = filtered.associate { it.uuid to container.repo.displayTitle(it) }
                    val sections = remember(filtered, sort, titles) { groupTimelineNotes(filtered, sort = sort, titles = titles) }
                    LazyColumn(
                        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 10.dp, bottom = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(if (ListDensity.isCompact(LocalListDensity.current)) 8.dp else 12.dp),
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
                                SwipeNoteRow(
                                    note = note,
                                    selecting = selecting,
                                    onSwipeDelete = { pendingDelete = listOf(note.uuid) },
                                ) {
                                    NoteCard(
                                        note = note,
                                        notebookName = notebooks[note.notebookUuid],
                                        title = container.repo.displayTitle(note),
                                        onOpen = { id ->
                                            if (selecting) {
                                                selected = if (id in selected) selected - id else selected + id
                                            } else {
                                                onOpen(id)
                                            }
                                        },
                                        snippet = previews[note.uuid],
                                        container = container,
                                        hasReminder = note.uuid in reminders,
                                        todoProgress = todoProgress[note.uuid],
                                        selected = note.uuid in selected,
                                        selecting = selecting,
                                        onLongPress = {
                                            selecting = true
                                            selected = selected + note.uuid
                                        },
                                        sharedTransitionScope = sharedTransitionScope,
                                        animatedVisibilityScope = animatedVisibilityScope,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        NoteSnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp))
    }
    val deleting = pendingDelete
    if (deleting != null) {
        TrashConfirmDialog(
            count = deleting.size,
            onConfirm = {
                pendingDelete = null
                selecting = false
                selected = emptySet()
                scope.launch { trashWithUndo(container, deleting, snackbar) }
            },
            onDismiss = { pendingDelete = null },
        )
    }
    val archiving = pendingArchive
    if (archiving != null) {
        ArchiveConfirmDialog(
            count = archiving.size,
            onConfirm = {
                pendingArchive = null
                selecting = false
                selected = emptySet()
                scope.launch { archiveWithUndo(container, archiving, snackbar) }
            },
            onDismiss = { pendingArchive = null },
        )
    }
    if (moving) {
        MoveNotebookDialog(
            notebooks = notebookList,
            container = container,
            onPick = { notebookId ->
                moving = false
                scope.launch {
                    selected.forEach { container.repo.moveToNotebook(it, notebookId) }
                    selecting = false
                    selected = emptySet()
                }
            },
            onDismiss = { moving = false },
        )
    }
    if (tagging) {
        BatchTagDialog(
            existingTags = existingTags,
            onPick = { name ->
                tagging = false
                scope.launch {
                    tagSelected(container, selected.toList(), name, snackbar)
                    selecting = false
                    selected = emptySet()
                }
            },
            onDismiss = { tagging = false },
        )
    }
}

@OptIn(ExperimentalSharedTransitionApi::class, ExperimentalLayoutApi::class)
@Composable
fun NoteCard(
    note: NoteEntity,
    notebookName: String?,
    title: String,
    onOpen: (String) -> Unit,
    snippet: String? = null,
    container: AppContainer? = null,
    hasReminder: Boolean = false,
    todoProgress: String? = null,
    selected: Boolean = false,
    selecting: Boolean = false,
    onLongPress: (() -> Unit)? = null,
    sharedTransitionScope: SharedTransitionScope? = null,
    animatedVisibilityScope: AnimatedVisibilityScope? = null,
    highlightQuery: String = "",
) {
    val timeFmt = SimpleDateFormat("HH:mm", Locale.CHINA)
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val paper = Papers.background(note.paperId, dark)
    val context = LocalContext.current
    val compact = ListDensity.isCompact(LocalListDensity.current)
    val listTextSize = LocalListTextSize.current
    var cardTags by remember(note.uuid, note.updatedAt) { mutableStateOf(emptyList<app.superbook.notes.data.db.TagEntity>()) }
    LaunchedEffect(note.uuid, note.updatedAt, container) {
        cardTags = if (container == null) {
            emptyList()
        } else {
            val locked = note.encrypted && (note.notebookUuid == null || !container.session.isNotebookUnlocked(note.notebookUuid))
            if (locked) emptyList() else runCatching { container.repo.tagsForNote(note.uuid) }.getOrDefault(emptyList())
        }
    }
    val cardPadH = if (compact) 14.dp else 18.dp
    val cardPadV = if (compact) 10.dp else 16.dp
    val snippetLines = if (compact) 1 else 2
    val thumbSize = if (compact) 40.dp else 56.dp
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
        color = if (selected) MaterialTheme.colorScheme.secondaryContainer else cardColor,
        onClick = { onOpen(note.uuid) },
        onLongClick = onLongPress,
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = cardPadH, vertical = cardPadV),
            verticalAlignment = Alignment.Top,
        ) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (selecting) {
                        Text(
                            if (selected) "☑" else "☐",
                            modifier = Modifier.padding(end = 8.dp),
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    Text(
                        highlightedText(title, highlightQuery),
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = ListTextSize.titleSp(listTextSize).sp,
                            lineHeight = ListTextSize.titleLineHeightSp(listTextSize).sp,
                        ),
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
                        todoProgress,
                    ).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontSize = ListTextSize.metaSp(listTextSize).sp,
                        lineHeight = ListTextSize.metaLineHeightSp(listTextSize).sp,
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
                if (!snippet.isNullOrBlank()) {
                    Text(
                        highlightedText(snippet, highlightQuery),
                        style = MaterialTheme.typography.bodyLarge.copy(
                            fontSize = ListTextSize.snippetSp(listTextSize).sp,
                            lineHeight = ListTextSize.snippetLineHeightSp(listTextSize).sp,
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = snippetLines,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = if (compact) 4.dp else 8.dp),
                    )
                }
                if (cardTags.isNotEmpty()) {
                    FlowRow(
                        modifier = Modifier.padding(top = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        cardTags.forEach { tag ->
                            TagChip(name = tag.name, colorId = tag.color)
                        }
                    }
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
                        .size(thumbSize)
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

internal suspend fun noteTodoProgress(container: AppContainer, note: NoteEntity): String? {
    val unlocked = !note.encrypted || (note.notebookUuid != null && container.session.isNotebookUnlocked(note.notebookUuid))
    val document = if (!unlocked) null else runCatching { container.repo.decodeDocument(note) }.getOrNull()
    return app.superbook.notes.domain.TodoProgress.visibleCounts(
        document = document,
        encrypted = note.encrypted,
        unlocked = unlocked,
        cardHidden = false,
    )?.label()
}
