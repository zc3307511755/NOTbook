package app.superbook.notes.ui.search

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import app.superbook.notes.AppContainer
import app.superbook.notes.data.db.NoteEntity
import app.superbook.notes.data.db.TagEntity
import app.superbook.notes.data.prefs.AppSettings
import app.superbook.notes.domain.RecentSearchMath
import app.superbook.notes.domain.SearchFilters
import app.superbook.notes.domain.SearchHighlight
import app.superbook.notes.domain.SearchResultsExport
import app.superbook.notes.domain.model.AttachmentKind
import app.superbook.notes.ui.components.EmptyStateMotion
import app.superbook.notes.ui.components.SearchBarField
import app.superbook.notes.ui.components.SecondaryScaffold
import app.superbook.notes.ui.components.SkeletonNoteList
import app.superbook.notes.ui.home.NoteCard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(androidx.compose.animation.ExperimentalSharedTransitionApi::class)
@Composable
fun SearchScreen(container: AppContainer, onBack: () -> Unit, onOpen: (String, String) -> Unit) {
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<NoteEntity>>(emptyList()) }
    var searched by remember { mutableStateOf(false) }
    var searching by remember { mutableStateOf(false) }
    var snippets by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var todoProgress by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var reminders by remember { mutableStateOf(emptySet<String>()) }
    var filters by remember { mutableStateOf(SearchFilters()) }
    var tags by remember { mutableStateOf<List<TagEntity>>(emptyList()) }
    var lockedNames by remember { mutableStateOf<List<String>>(emptyList()) }
    var exportConfirm by remember { mutableStateOf(false) }
    var exportPreview by remember { mutableStateOf("") }
    var exportStatus by remember { mutableStateOf<String?>(null) }
    var exportStatusError by remember { mutableStateOf(true) }
    val notebooks by container.repo.notebooks().collectAsState(initial = emptyList())
    val settings by container.settings.settings.collectAsState(initial = AppSettings())
    val names = notebooks.associate { it.uuid to it.name }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val sessionRev by container.session.revision.collectAsState()
    val queryNow = rememberUpdatedState(query)
    val filtersNow = rememberUpdatedState(filters)
    val exportSaver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(SearchResultsExport.MIME)) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                SearchResultsExport.refuseIfAppLocked(
                    container.settings.lockEnabled(),
                    container.session.appUnlocked,
                )?.let { error(it) }
                val plan = container.repo.searchExportPlan(queryNow.value, filtersNow.value)
                if (plan.items.isEmpty()) {
                    error(
                        if (plan.skippedLocked > 0) {
                            SearchResultsExport.resultMessage(0, plan.skippedLocked, plan.filteredOnly)
                        } else {
                            SearchResultsExport.EMPTY
                        },
                    )
                }
                val markdown = SearchResultsExport.markdown(plan.items, plan.query, plan.filteredOnly)
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(markdown.toByteArray(Charsets.UTF_8))
                    } ?: error(SearchResultsExport.WRITE_FAILED)
                }
                plan
            }.onSuccess { plan ->
                exportStatusError = false
                exportStatus = SearchResultsExport.resultMessage(plan.exported, plan.skippedLocked, plan.filteredOnly)
            }.onFailure {
                exportStatusError = true
                exportStatus = it.message ?: "无法导出搜索结果"
            }
        }
    }
    LaunchedEffect(Unit) { tags = container.repo.visibleTags() }
    LaunchedEffect(sessionRev, notebooks) {
        lockedNames = container.repo.lockedNotebookNames()
    }
    val recentSuggestions = remember(settings.recentSearches, lockedNames) {
        RecentSearchMath.visibleSuggestions(settings.recentSearches, lockedNames)
    }
    LaunchedEffect(query, filters, sessionRev) {
        searched = false
        lockedNames = container.repo.lockedNotebookNames()
        if (query.isBlank() && !filters.isActive()) {
            results = emptyList()
            snippets = emptyMap()
            todoProgress = emptyMap()
            searching = false
            return@LaunchedEffect
        }
        searching = true
        delay(200)
        results = container.repo.search(query, filters)
        snippets = results.associate { note ->
            val body = runCatching { container.repo.decodeDocument(note).plainText() }.getOrDefault("")
            note.uuid to SearchHighlight.snippetAround(body, query, 80)
        }
        todoProgress = results.mapNotNull { note ->
            app.superbook.notes.ui.home.noteTodoProgress(container, note)?.let { note.uuid to it }
        }.toMap()
        reminders = container.repo.enabledReminders().mapNotNull { it.noteUuid }.toSet()
        if (query.isNotBlank()) {
            container.settings.rememberRecentSearch(query, lockedNames)
        }
        searching = false
        searched = true
    }
    SecondaryScaffold(title = "搜索", onBack = onBack) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 18.dp)) {
            SearchBarField(
                value = query,
                onValueChange = { query = it },
                placeholder = "标题、正文或笔记本",
            )
            TextButton(onClick = {
                scope.launch {
                    SearchResultsExport.refuseIfAppLocked(
                        container.settings.lockEnabled(),
                        container.session.appUnlocked,
                    )?.let { message ->
                        exportStatusError = true
                        exportStatus = message
                        return@launch
                    }
                    val plan = container.repo.searchExportPlan(query, filters)
                    if (plan.items.isEmpty()) {
                        exportStatusError = true
                        exportStatus = if (plan.skippedLocked > 0) {
                            SearchResultsExport.resultMessage(0, plan.skippedLocked, plan.filteredOnly)
                        } else {
                            SearchResultsExport.EMPTY
                        }
                    } else {
                        exportPreview = SearchResultsExport.confirmBody(
                            plan.exported,
                            plan.query,
                            plan.filteredOnly,
                            plan.skippedLocked,
                        )
                        exportConfirm = true
                    }
                }
            }) { Text(SearchResultsExport.ACTION) }
            Text(
                SearchResultsExport.notice(),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (exportStatus != null) {
                Text(
                    exportStatus!!,
                    color = if (exportStatusError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                notebooks.filter { !it.encrypted || container.session.isNotebookUnlocked(it.uuid) }.forEach { nb ->
                    FilterChip(
                        selected = filters.notebookUuid == nb.uuid,
                        onClick = {
                            filters = filters.copy(
                                notebookUuid = if (filters.notebookUuid == nb.uuid) null else nb.uuid,
                                uncategorizedOnly = false,
                            )
                        },
                        label = { Text(nb.name) },
                    )
                }
                FilterChip(selected = filters.uncategorizedOnly, onClick = { filters = filters.copy(uncategorizedOnly = !filters.uncategorizedOnly, notebookUuid = null) }, label = { Text("未分类") })
                tags.forEach { tag ->
                    val tagSelected = tag.uuid in filters.tagUuids
                    FilterChip(
                        selected = tagSelected,
                        onClick = {
                            val next = filters.tagUuids.toMutableSet()
                            if (!next.add(tag.uuid)) next.remove(tag.uuid)
                            filters = filters.copy(tagUuids = next)
                        },
                        label = {
                            Text(
                                if (tagSelected) {
                                    "${app.superbook.notes.domain.AccessibilityCopy.selectedCue()} ${tag.name}"
                                } else {
                                    tag.name
                                },
                            )
                        },
                        leadingIcon = app.superbook.notes.domain.TagColors.option(tag.color)?.let { accent ->
                            {
                                androidx.compose.foundation.layout.Box(
                                    Modifier
                                        .size(8.dp)
                                        .clip(androidx.compose.foundation.shape.CircleShape)
                                        .background(androidx.compose.ui.graphics.Color(accent.argb)),
                                )
                            }
                        },
                    )
                }
                listOf(
                    AttachmentKind.IMAGE to "图片",
                    AttachmentKind.VIDEO to "视频",
                    AttachmentKind.AUDIO to "录音",
                    AttachmentKind.SIGNATURE to "签名",
                ).forEach { (kind, label) ->
                    FilterChip(
                        selected = filters.attachmentKind == kind.name,
                        onClick = { filters = filters.copy(attachmentKind = if (filters.attachmentKind == kind.name) null else kind.name) },
                        label = { Text(label) },
                    )
                }
                FilterChip(selected = filters.pinnedOnly, onClick = { filters = filters.copy(pinnedOnly = !filters.pinnedOnly) }, label = { Text("置顶") })
                FilterChip(selected = filters.favoriteOnly, onClick = { filters = filters.copy(favoriteOnly = !filters.favoriteOnly) }, label = { Text("收藏") })
                FilterChip(selected = filters.reminderOnly, onClick = { filters = filters.copy(reminderOnly = !filters.reminderOnly) }, label = { Text("提醒") })
                if (filters.isActive()) {
                    TextButton(onClick = { filters = SearchFilters() }) { Text("清除筛选") }
                }
            }
            when {
                query.isBlank() && !filters.isActive() -> {
                    if (recentSuggestions.isEmpty()) {
                        EmptyStateMotion(
                            "搜索笔记",
                            "输入标题、正文或笔记本名称，也可以只用筛选。",
                            Modifier.weight(1f),
                        )
                    } else {
                        Column(Modifier.weight(1f).padding(top = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row {
                                Text(
                                    "最近搜索",
                                    style = MaterialTheme.typography.titleSmall,
                                    modifier = Modifier.weight(1f).padding(top = 12.dp),
                                )
                                TextButton(onClick = { scope.launch { container.settings.clearRecentSearches() } }) {
                                    Text("清除最近搜索")
                                }
                            }
                            recentSuggestions.forEach { item ->
                                FilterChip(
                                    selected = false,
                                    onClick = { query = item },
                                    label = { Text(item) },
                                )
                            }
                        }
                    }
                }
                searching -> SkeletonNoteList(Modifier.weight(1f).padding(top = 8.dp))
                searched && results.isEmpty() -> Column(Modifier.weight(1f)) {
                    EmptyStateMotion(
                        if (query.isBlank()) "没有符合筛选的笔记" else "没有找到「$query」",
                        "可以换个搜索词，或清除筛选后再试。锁定的笔记本不会出现在结果里。",
                        Modifier.weight(1f),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (query.isNotBlank()) {
                            TextButton(onClick = { query = "" }) { Text("换个搜索词") }
                        }
                        if (filters.isActive()) {
                            TextButton(onClick = { filters = SearchFilters() }) { Text("清除筛选") }
                        }
                    }
                }
                else -> LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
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
                            todoProgress = todoProgress[note.uuid],
                            highlightQuery = query,
                        )
                    }
                }
            }
        }
    }
    if (exportConfirm) {
        AlertDialog(
            onDismissRequest = { exportConfirm = false },
            title = { Text(SearchResultsExport.ACTION) },
            text = { Text(exportPreview) },
            confirmButton = {
                TextButton(onClick = {
                    exportConfirm = false
                    exportSaver.launch(SearchResultsExport.FILE_NAME)
                }) { Text(SearchResultsExport.CONFIRM) }
            },
            dismissButton = { TextButton(onClick = { exportConfirm = false }) { Text("取消") } },
        )
    }
}

@Composable
fun highlightedText(text: String, query: String) = buildAnnotatedString {
    val ranges = SearchHighlight.ranges(text, query)
    if (ranges.isEmpty()) {
        append(text)
        return@buildAnnotatedString
    }
    var cursor = 0
    ranges.forEach { range ->
        if (range.start > cursor) append(text.substring(cursor, range.start))
        withStyle(SpanStyle(fontWeight = FontWeight.Bold, background = MaterialTheme.colorScheme.secondaryContainer)) {
            append(text.substring(range.start, range.end.coerceAtMost(text.length)))
        }
        cursor = range.end
    }
    if (cursor < text.length) append(text.substring(cursor))
}
