package app.superbook.notes.ui.home

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import app.superbook.notes.AppContainer
import app.superbook.notes.ui.components.BlackPlusButton
import app.superbook.notes.ui.components.EmptyStateMotion
import app.superbook.notes.ui.components.GlassSurface
import app.superbook.notes.domain.MarkdownCodec
import app.superbook.notes.domain.NotebookColors
import app.superbook.notes.domain.NotebookDuplicate
import app.superbook.notes.data.prefs.AppSettings
import app.superbook.notes.domain.NotebookListSort
import app.superbook.notes.domain.NotebookListSortItem
import app.superbook.notes.domain.NotebookLiveCount
import app.superbook.notes.domain.NotebookNameSearch
import app.superbook.notes.domain.NotebookNoteSearch
import app.superbook.notes.domain.NotebookOrder
import app.superbook.notes.domain.NotebookPin
import app.superbook.notes.domain.RecoveryKeys
import app.superbook.notes.ui.components.SearchBarField
import app.superbook.notes.ui.components.TagColorDot
import app.superbook.notes.export.MarkdownExporter
import app.superbook.notes.export.PdfExporter
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import app.superbook.notes.ui.components.SecondaryScaffold
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.launch
import java.io.File

@Composable
fun NotebooksScreen(
    container: AppContainer,
    onOpenNotebook: (String) -> Unit,
    createSignal: Int = 0,
) {
    val notebooks by container.repo.notebooks().collectAsState(initial = emptyList())
    val liveNotes by container.repo.observeActiveNotes().collectAsState(initial = emptyList())
    val sessionRev by container.session.revision.collectAsState()
    val settings by container.settings.settings.collectAsState(initial = AppSettings())
    val sort = NotebookListSort.normalize(settings.notebookListSort)
    val counts = NotebookLiveCount.countsByNotebook(liveNotes)
    val uncategorizedCount = NotebookLiveCount.uncategorizedCount(liveNotes)
    val scope = rememberCoroutineScope()
    var creating by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    var query by remember { mutableStateOf("") }
    val filteredNotebooks = NotebookNameSearch.filter(notebooks, query)
    val visibleNotebooks = remember(filteredNotebooks, sort, counts, sessionRev) {
        val arranged = NotebookListSort.arrange(
            filteredNotebooks.mapIndexed { index, notebook ->
                val unlocked = sessionRev >= 0 && container.session.isNotebookUnlocked(notebook.uuid)
                NotebookListSortItem(
                    uuid = notebook.uuid,
                    name = notebook.name,
                    pinned = notebook.pinnedAt != null,
                    liveCount = if (NotebookLiveCount.revealsHiddenCount(notebook, unlocked)) null else (counts[notebook.uuid] ?: 0),
                    manualIndex = index,
                )
            },
            sort,
        )
        val byId = filteredNotebooks.associateBy { it.uuid }
        arranged.mapNotNull { byId[it.uuid] }
    }
    val showUncategorized = NotebookNameSearch.matches(NotebookLiveCount.UNCATEGORIZED_LABEL, query)
    val searching = query.isNotBlank()
    var coloringId by remember { mutableStateOf<String?>(null) }
    var actionError by remember { mutableStateOf<String?>(null) }
    var unlockId by remember { mutableStateOf<String?>(null) }
    var password by remember { mutableStateOf("") }
    var recoveryInput by remember { mutableStateOf("") }
    var useRecovery by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    androidx.compose.runtime.LaunchedEffect(createSignal) {
        if (createSignal > 0) creating = true
    }

    Column(Modifier.fillMaxSize()) {
        if (actionError != null) {
            Text(
                actionError!!,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp),
            )
        }
        SearchBarField(
            value = query,
            onValueChange = { query = it },
            placeholder = NotebookNameSearch.PLACEHOLDER,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
        )
        if (searching) {
            TextButton(onClick = { query = "" }, modifier = Modifier.padding(horizontal = 8.dp)) {
                Text(NotebookNameSearch.CLEAR)
            }
        }
        Row(
            Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            listOf(NotebookListSort.MANUAL, NotebookListSort.NAME, NotebookListSort.COUNT).forEach { mode ->
                FilterChip(
                    selected = sort == mode,
                    onClick = { scope.launch { container.settings.setNotebookListSort(mode) } },
                    label = { Text(NotebookListSort.label(mode)) },
                )
            }
        }
        if (!NotebookListSort.showsManualMove(sort)) {
            Text(
                NotebookListSort.MANUAL_ONLY_MOVE,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 2.dp),
            )
        }
        if (notebooks.isEmpty() && !showUncategorized) {
            EmptyStateMotion("还没有笔记本", "点右下角按钮新建一个。", Modifier.weight(1f))
        } else if (visibleNotebooks.isEmpty() && !showUncategorized) {
            Column(Modifier.weight(1f).fillMaxWidth()) {
                EmptyStateMotion(
                    NotebookNameSearch.EMPTY_TITLE,
                    NotebookNameSearch.EMPTY_BODY,
                    Modifier.weight(1f),
                )
                TextButton(
                    onClick = { query = "" },
                    modifier = Modifier.align(Alignment.CenterHorizontally).padding(bottom = 16.dp),
                ) { Text(NotebookNameSearch.CLEAR) }
            }
        } else LazyColumn(contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.weight(1f)) {
            if (showUncategorized) {
                item(key = NotebookLiveCount.UNCATEGORIZED_ID) {
                    GlassSurface(
                        modifier = Modifier.fillMaxWidth(),
                        onClick = { onOpenNotebook(NotebookLiveCount.UNCATEGORIZED_ID) },
                    ) {
                        Column(Modifier.padding(16.dp)) {
                            Text(NotebookLiveCount.UNCATEGORIZED_LABEL, style = MaterialTheme.typography.titleMedium)
                            Text(
                                NotebookLiveCount.uncategorizedSubtitle(uncategorizedCount),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
            items(visibleNotebooks, key = { it.uuid }) { nb ->
                val pinnedIds = notebooks.filter { it.pinnedAt != null }.map { it.uuid }
                val unpinnedIds = notebooks.filter { it.pinnedAt == null }.map { it.uuid }
                val ids = NotebookOrder.groupFor(nb.uuid, pinnedIds, unpinnedIds)
                GlassSurface(
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        if (nb.encrypted && !container.session.isNotebookUnlocked(nb.uuid)) {
                            unlockId = nb.uuid
                            password = ""
                            recoveryInput = ""
                            useRecovery = false
                            error = null
                        } else onOpenNotebook(nb.uuid)
                    },
                ) {
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        val accent = NotebookColors.option(nb.color)?.let { Color(it.argb) }
                        if (accent != null) {
                            Box(
                                Modifier
                                    .padding(end = 12.dp)
                                    .width(6.dp)
                                    .height(48.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(accent),
                            )
                        }
                        Column(Modifier.weight(1f)) {
                            Text(nb.name, style = MaterialTheme.typography.titleMedium)
                            Text(
                                NotebookLiveCount.subtitle(
                                    notebook = nb,
                                    unlocked = sessionRev >= 0 && container.session.isNotebookUnlocked(nb.uuid),
                                    count = counts[nb.uuid] ?: 0,
                                ),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (nb.encrypted) Icon(Icons.Filled.Lock, contentDescription = "加密")
                        Column {
                            TextButton(
                                onClick = { scope.launch { container.repo.pinNotebook(nb.uuid, nb.pinnedAt == null) } },
                            ) { Text(NotebookPin.label(nb.pinnedAt != null)) }
                            if (NotebookListSort.showsManualMove(sort)) {
                                TextButton(
                                    onClick = { scope.launch { container.repo.moveNotebook(nb.uuid, -1) } },
                                    enabled = NotebookOrder.canMoveUp(ids, nb.uuid),
                                ) { Text(NotebookOrder.UP) }
                                TextButton(
                                    onClick = { scope.launch { container.repo.moveNotebook(nb.uuid, 1) } },
                                    enabled = NotebookOrder.canMoveDown(ids, nb.uuid),
                                ) { Text(NotebookOrder.DOWN) }
                            }
                            TextButton(
                                onClick = {
                                    if (nb.encrypted && !container.session.isNotebookUnlocked(nb.uuid)) {
                                        actionError = NotebookDuplicate.LOCKED
                                    } else {
                                        scope.launch {
                                            runCatching { container.repo.duplicateNotebook(nb.uuid) }
                                                .onSuccess { copy ->
                                                    actionError = null
                                                    onOpenNotebook(copy.uuid)
                                                }
                                                .onFailure { actionError = it.message ?: "无法复制笔记本" }
                                        }
                                    }
                                },
                            ) { Text(NotebookDuplicate.ACTION) }
                            TextButton(onClick = { coloringId = nb.uuid; actionError = null }) { Text(NotebookColors.PICK) }
                        }
                    }
                }
            }
        }
    }

    if (creating) {
        AlertDialog(
            onDismissRequest = { creating = false },
            title = { Text("新建笔记本") },
            text = { OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("名称") }) },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        container.repo.createNotebook(name)
                        name = ""
                        creating = false
                    }
                }) { Text("创建") }
            },
            dismissButton = { TextButton(onClick = { creating = false }) { Text("取消") } },
        )
    }

    if (unlockId != null) {
        AlertDialog(
            onDismissRequest = { unlockId = null },
            title = { Text("解锁笔记本") },
            text = {
                Column {
                    if (!useRecovery) {
                        OutlinedTextField(value = password, onValueChange = { password = it }, label = { Text("密码") }, visualTransformation = PasswordVisualTransformation())
                    } else {
                        OutlinedTextField(value = recoveryInput, onValueChange = { recoveryInput = it }, label = { Text("恢复密钥") })
                    }
                    TextButton(onClick = { useRecovery = !useRecovery; error = null }) {
                        Text(if (useRecovery) "改用笔记本密码" else "使用恢复密钥")
                    }
                    if (error != null) Text(error!!, color = MaterialTheme.colorScheme.error)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        val id = unlockId!!
                        val ok = if (useRecovery) {
                            container.repo.unlockNotebookWithRecovery(id, recoveryInput)
                        } else {
                            container.repo.unlockNotebook(id, password.toCharArray())
                        }
                        if (ok) {
                            unlockId = null
                            onOpenNotebook(id)
                        } else error = if (useRecovery) "恢复密钥不正确" else "密码不正确"
                    }
                }) { Text("解锁") }
            },
            dismissButton = { TextButton(onClick = { unlockId = null }) { Text("取消") } },
        )
    }

    val coloring = notebooks.firstOrNull { it.uuid == coloringId }
    if (coloring != null) {
        NotebookColorDialog(
            selected = coloring.color,
            onPick = { color ->
                scope.launch {
                    container.repo.setNotebookColor(coloring.uuid, color)
                    coloringId = null
                }
            },
            onDismiss = { coloringId = null },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NotebookColorDialog(
    selected: String?,
    onPick: (String?) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(NotebookColors.PICK) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(NotebookColors.HINT, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    TagColorDot(
                        colorId = null,
                        selected = selected.isNullOrBlank(),
                        onClick = { onPick(null) },
                    )
                    NotebookColors.palette.forEach { option ->
                        TagColorDot(
                            colorId = option.id,
                            selected = selected == option.id,
                            onClick = { onPick(option.id) },
                        )
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("完成") } },
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalSharedTransitionApi::class)
@Composable
fun NotebookNotesScreen(
    container: AppContainer,
    notebookId: String,
    onBack: () -> Unit,
    onOpen: (String) -> Unit,
    onOpenNotebook: (String) -> Unit,
    onNew: () -> Unit,
    sharedTransitionScope: SharedTransitionScope? = null,
    animatedVisibilityScope: AnimatedVisibilityScope? = null,
) {
    val uncategorized = notebookId == NotebookLiveCount.UNCATEGORIZED_ID
    val notesFlow = remember(notebookId) {
        if (uncategorized) container.repo.notesUncategorized() else container.repo.notesInNotebook(notebookId)
    }
    val notes by notesFlow.collectAsState(initial = emptyList())
    var noteQuery by remember { mutableStateOf("") }
    var searchedNotes by remember { mutableStateOf(notes) }
    var previews by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var todoProgress by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var reminders by remember { mutableStateOf(emptySet<String>()) }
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
    androidx.compose.runtime.LaunchedEffect(notes) {
        previews = notes.associate { note -> note.uuid to notePreview(container, note) }
        todoProgress = notes.mapNotNull { note -> noteTodoProgress(container, note)?.let { note.uuid to it } }.toMap()
        reminders = container.repo.enabledReminders().mapNotNull { it.noteUuid }.toSet()
    }
    val notebooks by container.repo.notebooks().collectAsState(initial = emptyList())
    val notebook = notebooks.firstOrNull { it.uuid == notebookId }
    val sessionRev by container.session.revision.collectAsState()
    val locked = !uncategorized && sessionRev >= 0 && notebook?.encrypted == true && !container.session.isNotebookUnlocked(notebookId)
    androidx.compose.runtime.LaunchedEffect(noteQuery, notes, sessionRev, locked) {
        searchedNotes = if (noteQuery.isBlank() || locked) {
            notes
        } else {
            container.repo.searchInNotebook(if (uncategorized) null else notebookId, noteQuery)
        }
    }
    val scope = rememberCoroutineScope()
    var unlockPassword by remember { mutableStateOf("") }
    var unlockRecovery by remember { mutableStateOf("") }
    var unlockWithRecovery by remember { mutableStateOf(false) }
    var unlockError by remember { mutableStateOf<String?>(null) }
    var encryptDialog by remember { mutableStateOf(false) }
    var recoveryKeyShown by remember { mutableStateOf<String?>(null) }
    var recoverySaved by remember { mutableStateOf(false) }
    var markdownPreview by remember { mutableStateOf<String?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf(false) }
    var rename by remember { mutableStateOf("") }
    var coloring by remember { mutableStateOf(false) }
    var duplicateError by remember { mutableStateOf<String?>(null) }
    var encryptError by remember { mutableStateOf<String?>(null) }
    var password by remember { mutableStateOf("") }
    var pdfPreview by remember { mutableStateOf<String?>(null) }
    val context = LocalContext.current
    val pdfSaver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                val ids = notes.filter { it.deletedAt == null && it.archivedAt == null }.map { it.uuid }
                val tmp = File(container.files.exportDir, "notebook-$notebookId.pdf")
                PdfExporter.writeNotes(container, ids, tmp)
                context.contentResolver.openOutputStream(uri)?.use { out -> tmp.inputStream().use { it.copyTo(out) } }
                    ?: error("无法写入所选位置")
            }
        }
    }
    val markdownSaver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/markdown")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                val tmp = File(container.files.exportDir, "notebook-$notebookId.md")
                MarkdownExporter.writeNotebook(container, notebookId, tmp)
                context.contentResolver.openOutputStream(uri)?.use { out -> tmp.inputStream().use { it.copyTo(out) } }
                    ?: error("无法写入所选位置")
            }
        }
    }
    val clipboard = LocalClipboardManager.current

    if (locked) {
        SecondaryScaffold(title = notebook?.name ?: "笔记本", onBack = onBack) { padding ->
            Column(Modifier.padding(padding).padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("这个笔记本已锁定")
                if (!unlockWithRecovery) {
                    OutlinedTextField(
                        value = unlockPassword,
                        onValueChange = { unlockPassword = it; unlockError = null },
                        label = { Text("密码") },
                        visualTransformation = PasswordVisualTransformation(),
                    )
                } else {
                    OutlinedTextField(
                        value = unlockRecovery,
                        onValueChange = { unlockRecovery = it; unlockError = null },
                        label = { Text("恢复密钥") },
                    )
                }
                TextButton(onClick = { unlockWithRecovery = !unlockWithRecovery; unlockError = null }) {
                    Text(if (unlockWithRecovery) "改用笔记本密码" else "使用恢复密钥")
                }
                if (unlockError != null) Text(unlockError!!, color = MaterialTheme.colorScheme.error)
                Button(onClick = {
                    scope.launch {
                        val ok = if (unlockWithRecovery) {
                            container.repo.unlockNotebookWithRecovery(notebookId, unlockRecovery)
                        } else {
                            container.repo.unlockNotebook(notebookId, unlockPassword.toCharArray())
                        }
                        if (!ok) {
                            unlockError = if (unlockWithRecovery) "恢复密钥不正确" else "密码不正确"
                        } else {
                            unlockPassword = ""
                            unlockRecovery = ""
                        }
                    }
                }) { Text("解锁") }
            }
        }
    } else {
    SecondaryScaffold(
        title = if (uncategorized) NotebookLiveCount.UNCATEGORIZED_LABEL else notebook?.name ?: "笔记本",
        onBack = onBack,
        actions = {
            if (!uncategorized) {
            TextButton(onClick = {
                rename = notebook?.name.orEmpty()
                renaming = true
            }) { Text("重命名") }
            TextButton(onClick = {
                scope.launch {
                    runCatching { container.repo.duplicateNotebook(notebookId) }
                        .onSuccess { copy ->
                            duplicateError = null
                            onOpenNotebook(copy.uuid)
                        }
                        .onFailure { duplicateError = it.message ?: "无法复制笔记本" }
                }
            }) { Text(NotebookDuplicate.ACTION) }
            TextButton(onClick = { coloring = true }) { Text(NotebookColors.PICK) }
            TextButton(onClick = { encryptError = null; encryptDialog = true }) { Text(if (notebook?.encrypted == true) "加密设置" else "加密") }
            TextButton(onClick = {
                scope.launch {
                    val ids = notes.filter { it.deletedAt == null && it.archivedAt == null }.map { it.uuid }
                    pdfPreview = PdfExporter.previewText(container, ids)
                }
            }) { Text("导出 PDF") }
            TextButton(onClick = {
                scope.launch {
                    markdownPreview = MarkdownExporter.previewNotebook(container, notebookId)
                }
            }) { Text("导出 Markdown") }
            TextButton(onClick = { confirmDelete = true }) { Text("删除") }
            }
        },
        floating = { BlackPlusButton(onClick = onNew, contentDescription = "新建笔记") },
    ) { padding ->
        val live = notes.filter { it.deletedAt == null && it.archivedAt == null }
        val searchingNotes = noteQuery.isNotBlank()
        val visible = if (searchingNotes) searchedNotes.filter { it.uuid in live.map { note -> note.uuid }.toSet() } else live
        Box(Modifier.padding(padding).fillMaxSize()) {
            Column(Modifier.fillMaxSize()) {
                SearchBarField(
                    value = noteQuery,
                    onValueChange = { noteQuery = it },
                    placeholder = NotebookNoteSearch.PLACEHOLDER,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
                if (searchingNotes) {
                    TextButton(onClick = { noteQuery = "" }, modifier = Modifier.padding(horizontal = 8.dp)) {
                        Text(NotebookNoteSearch.CLEAR)
                    }
                }
                if (selecting) {
                    MultiSelectBar(
                        count = selected.size,
                        onPin = {
                            scope.launch {
                                val chosen = visible.filter { it.uuid in selected }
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
                                val ordered = app.superbook.notes.domain.NoteMerge.orderedSelection(
                                    visible.map { it.uuid },
                                    selected,
                                )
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
                if (live.isEmpty()) {
                    EmptyStateMotion(
                        "这个笔记本还没有笔记",
                        "点右下角开始写。",
                        Modifier.fillMaxSize(),
                    )
                } else if (searchingNotes && visible.isEmpty()) {
                    Column(Modifier.fillMaxSize()) {
                        EmptyStateMotion(
                            NotebookNoteSearch.EMPTY_TITLE,
                            NotebookNoteSearch.EMPTY_BODY,
                            Modifier.weight(1f),
                        )
                        TextButton(
                            onClick = { noteQuery = "" },
                            modifier = Modifier.align(Alignment.CenterHorizontally).padding(bottom = 16.dp),
                        ) { Text(NotebookNoteSearch.CLEAR) }
                    }
                } else {
                    LazyColumn(contentPadding = PaddingValues(horizontal = 18.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(if (app.superbook.notes.domain.ListDensity.isCompact(app.superbook.notes.ui.theme.LocalListDensity.current)) 8.dp else 12.dp)) {
                        items(visible, key = { it.uuid }) { note ->
                            SwipeNoteRow(
                                note = note,
                                selecting = selecting,
                                onSwipeDelete = { pendingDelete = listOf(note.uuid) },
                            ) {
                                NoteCard(
                                    note = note,
                                    notebookName = if (uncategorized) NotebookLiveCount.UNCATEGORIZED_LABEL else notebook?.name,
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
            if (duplicateError != null) {
                Text(
                    duplicateError!!,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.align(Alignment.TopCenter).padding(12.dp),
                )
            }
            NoteSnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp))
        }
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
            notebooks = notebooks,
            container = container,
            onPick = { target ->
                moving = false
                scope.launch {
                    selected.forEach { container.repo.moveToNotebook(it, target) }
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

    if (encryptDialog) {
        AlertDialog(
            onDismissRequest = { encryptDialog = false },
            title = { Text(if (notebook?.encrypted == true) "解除加密" else "加密笔记本") },
            text = {
                Column {
                    Text(
                        if (notebook?.encrypted == true) {
                            "解除加密后，这些笔记会恢复为普通本地笔记。请输入当前笔记本密码。恢复密钥也可以用来解锁，但不能代替解除加密时的密码确认。"
                        } else {
                            "加密后，未解锁时这些笔记不会出现在时间线和搜索中。新密码至少 6 位。加密成功后会生成一次恢复密钥，请立即保存。恢复密钥可以稍后解锁这个笔记本。"
                        },
                    )
                    OutlinedTextField(value = password, onValueChange = { password = it; encryptError = null }, label = { Text("密码") }, visualTransformation = PasswordVisualTransformation())
                    if (notebook?.encrypted == true && notebook.recoveryWrappedDek == null) {
                        TextButton(onClick = {
                            scope.launch {
                                runCatching { container.repo.generateRecoveryKeyForUnlockedNotebook(notebookId) }
                                    .onSuccess { key ->
                                        encryptDialog = false
                                        recoverySaved = false
                                        recoveryKeyShown = key
                                    }
                                    .onFailure { encryptError = it.message ?: "无法生成恢复密钥" }
                            }
                        }) { Text("生成恢复密钥") }
                    }
                    if (encryptError != null) Text(encryptError!!, color = MaterialTheme.colorScheme.error)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val removing = notebook?.encrypted == true
                    if (removing && password.length < 4) {
                        encryptError = "请输入当前笔记本密码"
                        return@TextButton
                    }
                    if (!removing && password.length < 6) {
                        encryptError = "新密码至少 6 位"
                        return@TextButton
                    }
                    scope.launch {
                        if (notebook?.encrypted == true) {
                            val removed = runCatching {
                                container.repo.removeNotebookEncryption(notebookId, password.toCharArray())
                            }.getOrElse {
                                encryptError = it.message ?: "无法解除加密"
                                false
                            }
                            if (removed) {
                                password = ""
                                encryptDialog = false
                            } else if (encryptError == null) {
                                encryptError = "密码不正确"
                            }
                        } else {
                            runCatching {
                                container.repo.encryptNotebook(notebookId, password.toCharArray())
                            }.onSuccess { key ->
                                password = ""
                                encryptDialog = false
                                recoverySaved = false
                                recoveryKeyShown = key
                            }.onFailure {
                                encryptError = it.message ?: "加密失败"
                            }
                        }
                    }
                }) { Text(if (notebook?.encrypted == true) "解除加密" else "加密") }
            },
            dismissButton = { TextButton(onClick = { encryptDialog = false }) { Text("取消") } },
        )
    }
    if (renaming) {
        AlertDialog(
            onDismissRequest = { renaming = false },
            title = { Text("重命名笔记本") },
            text = { OutlinedTextField(value = rename, onValueChange = { rename = it }, label = { Text("名称") }) },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        container.repo.renameNotebook(notebookId, rename)
                        renaming = false
                    }
                }) { Text("保存") }
            },
            dismissButton = { TextButton(onClick = { renaming = false }) { Text("取消") } },
        )
    }
    if (coloring) {
        NotebookColorDialog(
            selected = notebook?.color,
            onPick = { color ->
                scope.launch {
                    container.repo.setNotebookColor(notebookId, color)
                    coloring = false
                }
            },
            onDismiss = { coloring = false },
        )
    }
    if (pdfPreview != null) {
        AlertDialog(
            onDismissRequest = { pdfPreview = null },
            title = { Text("导出笔记本 PDF") },
            text = { androidx.compose.material3.Text(pdfPreview!!) },
            confirmButton = {
                TextButton(onClick = {
                    pdfPreview = null
                    pdfSaver.launch("superbook-notebook.pdf")
                }) { Text("选择保存位置") }
            },
            dismissButton = { TextButton(onClick = { pdfPreview = null }) { Text("取消") } },
        )
    }
    if (markdownPreview != null) {
        AlertDialog(
            onDismissRequest = { markdownPreview = null },
            title = { Text("导出笔记本 Markdown") },
            text = { Text(markdownPreview!! + "\n\n" + MarkdownCodec.PRIVACY_NOTICE) },
            confirmButton = {
                TextButton(onClick = {
                    markdownPreview = null
                    markdownSaver.launch("superbook-notebook.md")
                }) { Text("选择保存位置") }
            },
            dismissButton = { TextButton(onClick = { markdownPreview = null }) { Text("取消") } },
        )
    }
    if (recoveryKeyShown != null) {
        AlertDialog(
            onDismissRequest = {},
            title = { Text("保存恢复密钥") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("这是这个笔记本的恢复密钥，只显示这一次。请复制并离线保存。应用不会保存恢复密钥原文。")
                    Text(recoveryKeyShown!!, style = MaterialTheme.typography.titleMedium)
                    TextButton(onClick = { clipboard.setText(AnnotatedString(recoveryKeyShown!!)) }) { Text("复制恢复密钥") }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = recoverySaved, onCheckedChange = { recoverySaved = it })
                        Text("我已保存恢复密钥")
                    }
                    Text(RecoveryKeys.CONFIRM_HINT, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { recoveryKeyShown = null },
                    enabled = recoverySaved,
                ) { Text("完成") }
            },
        )
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("删除笔记本") },
            text = { Text("其中的笔记会移到回收站，提醒会取消。") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    scope.launch {
                        container.deleteNotebook(notebookId)
                        onBack()
                    }
                }) { Text("删除") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("取消") } },
        )
    }
    }
}
