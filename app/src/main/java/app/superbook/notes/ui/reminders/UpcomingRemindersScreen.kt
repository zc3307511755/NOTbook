package app.superbook.notes.ui.reminders

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.superbook.notes.AppContainer
import app.superbook.notes.data.prefs.AppSettings
import app.superbook.notes.domain.AccessibilityCopy
import app.superbook.notes.domain.UpcomingReminderExport
import app.superbook.notes.domain.UpcomingReminderItem
import app.superbook.notes.domain.UpcomingReminderKind
import app.superbook.notes.domain.UpcomingReminderSearch
import app.superbook.notes.domain.UpcomingReminderSort
import app.superbook.notes.domain.UpcomingReminders
import app.superbook.notes.ui.components.EmptyStateMotion
import app.superbook.notes.ui.components.GlassSurface
import app.superbook.notes.ui.components.SearchBarField
import app.superbook.notes.ui.components.SecondaryScaffold
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.TimeZone

@Composable
fun UpcomingRemindersScreen(
    container: AppContainer,
    onBack: () -> Unit,
    onOpenNote: (String) -> Unit,
    onOpenCountdown: (String) -> Unit,
) {
    val sessionRev by container.session.revision.collectAsState()
    val settings by container.settings.settings.collectAsState(initial = AppSettings())
    val sort = UpcomingReminderSort.normalize(settings.upcomingReminderSort)
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var items by remember { mutableStateOf<List<UpcomingReminderItem>>(emptyList()) }
    var resumeTick by remember { mutableIntStateOf(0) }
    var notice by remember { mutableStateOf<String?>(null) }
    var noticeError by remember { mutableStateOf(true) }
    var query by remember { mutableStateOf("") }
    var exportConfirm by remember { mutableStateOf(false) }
    var exportPreview by remember { mutableStateOf("") }
    val lifecycleOwner = LocalLifecycleOwner.current
    val zone = remember { TimeZone.getDefault() }
    val searching = query.isNotBlank()
    val filteredItems = UpcomingReminderSearch.filter(items, query, zone)
    val visibleItems = remember(filteredItems, sort) {
        UpcomingReminderSort.arrange(filteredItems, sort)
    }
    val noSearchHits = searching && visibleItems.isEmpty() && items.isNotEmpty()

    val exportSaver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(UpcomingReminderExport.MIME)) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                UpcomingReminderExport.refuseIfAppLocked(
                    container.settings.lockEnabled(),
                    container.session.appUnlocked,
                )?.let { error(it) }
                val plan = container.repo.upcomingReminderExportPlan(zone = zone)
                if (plan.items.isEmpty()) error(UpcomingReminderExport.EMPTY)
                val markdown = UpcomingReminderExport.markdown(plan.items)
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(markdown.toByteArray(Charsets.UTF_8))
                    } ?: error(UpcomingReminderExport.WRITE_FAILED)
                }
                plan
            }.onSuccess { plan ->
                noticeError = false
                notice = UpcomingReminderExport.resultMessage(plan.exported)
            }.onFailure {
                noticeError = true
                notice = it.message ?: "无法导出即将到来的提醒"
            }
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) resumeTick++
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(sessionRev, resumeTick) {
        items = container.repo.upcomingReminders()
    }

    SecondaryScaffold(title = UpcomingReminders.TITLE, onBack = onBack) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            Text(
                UpcomingReminders.DELIVERY_NOTICE,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
            if (items.isNotEmpty() || searching) {
                SearchBarField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = UpcomingReminderSearch.PLACEHOLDER,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
                if (searching) {
                    TextButton(onClick = { query = "" }, modifier = Modifier.padding(horizontal = 8.dp)) {
                        Text(UpcomingReminderSearch.CLEAR)
                    }
                }
                Row(
                    Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    listOf(UpcomingReminderSort.TIME, UpcomingReminderSort.TITLE).forEach { mode ->
                        val selectedSort = sort == mode
                        val label = UpcomingReminderSort.label(mode)
                        FilterChip(
                            selected = selectedSort,
                            onClick = { scope.launch { container.settings.setUpcomingReminderSort(mode) } },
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
            }
            TextButton(
                onClick = {
                    scope.launch {
                        UpcomingReminderExport.refuseIfAppLocked(
                            container.settings.lockEnabled(),
                            container.session.appUnlocked,
                        )?.let { message ->
                            noticeError = true
                            notice = message
                            return@launch
                        }
                        val plan = container.repo.upcomingReminderExportPlan(zone = zone)
                        if (plan.items.isEmpty()) {
                            noticeError = true
                            notice = UpcomingReminderExport.EMPTY
                        } else {
                            exportPreview = UpcomingReminderExport.confirmBody(plan.exported)
                            exportConfirm = true
                        }
                    }
                },
                modifier = Modifier.padding(horizontal = 8.dp),
            ) { Text(UpcomingReminderExport.ACTION) }
            Text(
                UpcomingReminderExport.notice(),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp),
            )
            if (notice != null) {
                Text(
                    notice!!,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                    color = if (noticeError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (items.isEmpty() && !searching) {
                EmptyStateMotion(UpcomingReminders.EMPTY_TITLE, UpcomingReminders.EMPTY_BODY, Modifier.weight(1f))
            } else if (noSearchHits) {
                Column(Modifier.weight(1f).fillMaxWidth()) {
                    EmptyStateMotion(UpcomingReminderSearch.EMPTY_TITLE, UpcomingReminderSearch.EMPTY_BODY, Modifier.weight(1f))
                    TextButton(
                        onClick = { query = "" },
                        modifier = Modifier.align(Alignment.CenterHorizontally).padding(bottom = 16.dp),
                    ) { Text(UpcomingReminderSearch.CLEAR) }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(visibleItems, key = { it.id }) { item ->
                        GlassSurface(
                            modifier = Modifier.fillMaxWidth(),
                            onClick = {
                                when (item.kind) {
                                    UpcomingReminderKind.NOTE -> {
                                        val noteId = item.noteUuid
                                        if (noteId != null && item.canOpen && !item.titleHidden) {
                                            onOpenNote(noteId)
                                        } else if (noteId != null && item.canOpen && item.titleHidden && container.session.appUnlocked) {
                                            onOpenNote(noteId)
                                        } else {
                                            noticeError = true
                                            notice = UpcomingReminders.LOCKED_OPEN
                                        }
                                    }
                                    UpcomingReminderKind.COUNTDOWN -> {
                                        if (item.titleHidden && !container.session.appUnlocked) {
                                            noticeError = true
                                            notice = UpcomingReminders.LOCKED_OPEN
                                        } else {
                                            item.countdownUuid?.let(onOpenCountdown)
                                        }
                                    }
                                    UpcomingReminderKind.DAILY -> Unit
                                }
                            },
                        ) {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(item.title, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    UpcomingReminderSearch.timeText(item.fireAt, zone),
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
    if (exportConfirm) {
        AlertDialog(
            onDismissRequest = { exportConfirm = false },
            title = { Text(UpcomingReminderExport.ACTION) },
            text = { Text(exportPreview) },
            confirmButton = {
                TextButton(onClick = {
                    exportConfirm = false
                    exportSaver.launch(UpcomingReminderExport.FILE_NAME)
                }) { Text(UpcomingReminderExport.CONFIRM) }
            },
            dismissButton = { TextButton(onClick = { exportConfirm = false }) { Text("取消") } },
        )
    }
}
