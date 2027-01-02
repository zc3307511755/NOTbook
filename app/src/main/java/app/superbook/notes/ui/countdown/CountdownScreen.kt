package app.superbook.notes.ui.countdown

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import app.superbook.notes.AppContainer
import app.superbook.notes.data.db.CountdownEntity
import app.superbook.notes.data.prefs.AppSettings
import app.superbook.notes.domain.AccessibilityCopy
import app.superbook.notes.domain.CountdownDuplicate
import app.superbook.notes.domain.CountdownExport
import app.superbook.notes.domain.CountdownExportItem
import app.superbook.notes.domain.CountdownImport
import app.superbook.notes.domain.CountdownListSort
import app.superbook.notes.domain.CountdownListSortItem
import app.superbook.notes.domain.Limits
import app.superbook.notes.domain.CountdownMath
import app.superbook.notes.domain.CountdownNameSearch
import app.superbook.notes.domain.LocalDates
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import app.superbook.notes.ui.components.EmptyStateMotion
import app.superbook.notes.ui.components.GlassSurface
import app.superbook.notes.ui.components.SearchBarField
import coil.compose.AsyncImage
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.UUID

@Composable
fun CountdownScreen(container: AppContainer, focusId: String? = null, createSignal: Int = 0) {
    val items by container.repo.countdowns().collectAsState(initial = emptyList())
    val settings by container.settings.settings.collectAsState(initial = AppSettings())
    val sort = CountdownListSort.normalize(settings.countdownListSort)
    val listState = rememberLazyListState()
    var editing by remember { mutableStateOf<CountdownEntity?>(null) }
    var creating by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf<CountdownEntity?>(null) }
    var editorError by remember { mutableStateOf<String?>(null) }
    var reminderIds by remember { mutableStateOf(emptySet<String>()) }
    var copiedTitle by remember { mutableStateOf<String?>(null) }
    var copiedMessage by remember { mutableStateOf<String?>(null) }
    var copyError by remember { mutableStateOf<String?>(null) }
    var query by remember { mutableStateOf("") }
    var exportConfirm by remember { mutableStateOf(false) }
    var exportPreview by remember { mutableStateOf("") }
    var exportStatus by remember { mutableStateOf<String?>(null) }
    var importStatus by remember { mutableStateOf<String?>(null) }
    var importError by remember { mutableStateOf<String?>(null) }
    val searching = query.isNotBlank()
    val filteredItems = CountdownNameSearch.filter(items, query) { it.title }
    val visibleItems = remember(filteredItems, sort) {
        val arranged = CountdownListSort.arrange(
            filteredItems.map { item ->
                CountdownListSortItem(
                    uuid = item.uuid,
                    title = item.title,
                    eventAt = item.eventAt,
                    pinned = item.pinned,
                )
            },
            sort,
        )
        val byId = filteredItems.associateBy { it.uuid }
        arranged.mapNotNull { byId[it.uuid] }
    }
    val noSearchHits = searching && visibleItems.isEmpty() && items.isNotEmpty()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val exportSaver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(CountdownExport.MIME)) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                CountdownExport.refuseIfAppLocked(
                    container.settings.lockEnabled(),
                    container.session.appUnlocked,
                )?.let { error(it) }
                val exportItems = container.repo.allCountdowns().map { item ->
                    CountdownExportItem(
                        title = item.title,
                        eventAt = item.eventAt,
                        repeatYearly = item.repeatYearly,
                        pinned = item.pinned,
                    )
                }
                if (exportItems.isEmpty()) error(CountdownExport.EMPTY)
                val markdown = CountdownExport.markdown(exportItems)
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(markdown.toByteArray(Charsets.UTF_8))
                    } ?: error(CountdownExport.WRITE_FAILED)
                }
                exportItems.size
            }.onSuccess { count ->
                exportStatus = "${CountdownExport.SUCCESS} 共 $count 个。"
            }.onFailure {
                exportStatus = it.message ?: "无法导出倒数日"
            }
        }
    }
    val importPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                CountdownImport.refuseIfAppLocked(
                    container.settings.lockEnabled(),
                    container.session.appUnlocked,
                )?.let { error(it) }
                val length = container.files.lengthOf(uri)
                if (length > Limits.MAX_COUNTDOWN_IMPORT_BYTES) error(CountdownImport.TOO_LARGE)
                val text = withContext(Dispatchers.IO) {
                    container.files.readUriCapped(uri, Limits.MAX_COUNTDOWN_IMPORT_BYTES).toString(Charsets.UTF_8)
                }
                val parsed = CountdownImport.parse(text)
                if (parsed.items.isEmpty()) error(CountdownImport.EMPTY)
                val imported = container.repo.importCountdownDays(parsed.items)
                CountdownImport.resultMessage(imported, parsed.skipped)
            }.onSuccess { message ->
                importError = null
                importStatus = message
            }.onFailure {
                importStatus = null
                importError = it.message ?: CountdownImport.UNREADABLE
            }
        }
    }
    LaunchedEffect(items) {
        reminderIds = container.repo.enabledReminders()
            .mapNotNull { reminder ->
                app.superbook.notes.domain.CountdownReminderMath.countdownUuid(reminder.uuid)
            }
            .toSet()
    }
    LaunchedEffect(focusId, visibleItems) {
        val index = visibleItems.indexOfFirst { it.uuid == focusId }
        if (index >= 0) listState.animateScrollToItem(index)
    }
    LaunchedEffect(createSignal) {
        if (createSignal > 0) creating = true
    }
    Column(Modifier.fillMaxSize()) {
        if (copyError != null) {
            Text(
                copyError!!,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 4.dp),
            )
        }
        TextButton(
            onClick = {
                scope.launch {
                    CountdownExport.refuseIfAppLocked(
                        container.settings.lockEnabled(),
                        container.session.appUnlocked,
                    )?.let { message ->
                        exportStatus = message
                        return@launch
                    }
                    val count = container.repo.allCountdowns().size
                    if (count <= 0) {
                        exportStatus = CountdownExport.EMPTY
                    } else {
                        exportPreview = CountdownExport.confirmBody(count)
                        exportConfirm = true
                    }
                }
            },
            modifier = Modifier.padding(horizontal = 8.dp),
        ) { Text(CountdownExport.ACTION) }
        Text(
            CountdownExport.notice(),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 2.dp),
        )
        if (exportStatus != null) {
            Text(
                exportStatus!!,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 4.dp),
            )
        }
        TextButton(
            onClick = {
                scope.launch {
                    CountdownImport.refuseIfAppLocked(
                        container.settings.lockEnabled(),
                        container.session.appUnlocked,
                    )?.let { message ->
                        importError = message
                        importStatus = null
                        return@launch
                    }
                    importError = null
                    importPicker.launch(CountdownImport.PICKER_TYPES)
                }
            },
            modifier = Modifier.padding(horizontal = 8.dp),
        ) { Text(CountdownImport.ACTION) }
        Text(
            CountdownImport.NOTICE,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 2.dp),
        )
        if (importStatus != null) {
            Text(
                importStatus!!,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 4.dp),
            )
        }
        if (importError != null) {
            Text(
                importError!!,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 4.dp),
            )
        }
        if (items.isNotEmpty() || searching) {
            SearchBarField(
                value = query,
                onValueChange = { query = it },
                placeholder = CountdownNameSearch.PLACEHOLDER,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
            if (searching) {
                TextButton(onClick = { query = "" }, modifier = Modifier.padding(horizontal = 8.dp)) {
                    Text(CountdownNameSearch.CLEAR)
                }
            }
            Row(
                Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                listOf(CountdownListSort.DATE, CountdownListSort.NAME).forEach { mode ->
                    val selectedSort = sort == mode
                    val label = CountdownListSort.label(mode)
                    FilterChip(
                        selected = selectedSort,
                        onClick = { scope.launch { container.settings.setCountdownListSort(mode) } },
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
        if (items.isEmpty() && !searching) {
            EmptyStateMotion("还没有倒数日", "点右下角按钮，记录生日、考试或纪念日。", Modifier.weight(1f))
        } else if (noSearchHits) {
            Column(Modifier.weight(1f).fillMaxWidth()) {
                EmptyStateMotion(CountdownNameSearch.EMPTY_TITLE, CountdownNameSearch.EMPTY_BODY, Modifier.weight(1f))
                TextButton(
                    onClick = { query = "" },
                    modifier = Modifier.align(Alignment.CenterHorizontally).padding(bottom = 16.dp),
                ) { Text(CountdownNameSearch.CLEAR) }
            }
        } else {
            LazyColumn(
                Modifier.weight(1f),
                state = listState,
                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(visibleItems, key = { it.uuid }) { item ->
                    CountdownCard(
                        item,
                        focused = item.uuid == focusId,
                        reminderOn = item.uuid in reminderIds,
                        onEdit = { editing = item },
                        onDelete = { confirmDelete = item },
                        onDuplicate = {
                            scope.launch {
                                runCatching { container.repo.duplicateCountdown(item.uuid) }
                                    .onSuccess { result ->
                                        copyError = null
                                        result.copy.let { copy ->
                                            container.repo.countdownReminder(copy.uuid)?.let { reminder ->
                                                container.scheduler.schedule(reminder)
                                            }
                                        }
                                        copiedTitle = result.copy.title
                                        copiedMessage = CountdownDuplicate.confirmation(
                                            result.copy.title,
                                            reminderCopied = result.reminderCopied,
                                            originalHadReminder = result.originalHadReminder,
                                        )
                                    }
                                    .onFailure { copyError = it.message ?: "无法复制倒数日" }
                            }
                        },
                        onTogglePin = {
                            scope.launch {
                                container.repo.upsertCountdown(item.copy(pinned = !item.pinned, updatedAt = System.currentTimeMillis()))
                            }
                        },
                    )
                }
            }
        }
    }
    if (creating || editing != null) {
        CountdownEditor(
            container,
            existing = editing,
            error = editorError,
            onError = { editorError = it },
            onDismiss = {
                creating = false
                editing = null
                editorError = null
            },
        )
    }
    val pendingDelete = confirmDelete
    if (pendingDelete != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            title = { Text("删除倒数日") },
            text = { Text("「${pendingDelete.title}」会从列表和小组件里去掉。") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = null
                    scope.launch {
                        val reminder = container.repo.countdownReminder(pendingDelete.uuid)
                        container.repo.deleteCountdown(pendingDelete.uuid)
                        reminder?.let { container.scheduler.cancelWithSnooze(it.requestCode) }
                    }
                }) { Text("删除") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = null }) { Text("取消") } },
        )
    }
    val shownCopy = copiedTitle
    val shownMessage = copiedMessage
    if (shownCopy != null && shownMessage != null) {
        AlertDialog(
            onDismissRequest = { copiedTitle = null; copiedMessage = null },
            title = { Text(CountdownDuplicate.ACTION) },
            text = { Text(shownMessage) },
            confirmButton = {
                TextButton(onClick = { copiedTitle = null; copiedMessage = null }) { Text("完成") }
            },
        )
    }
    if (exportConfirm) {
        AlertDialog(
            onDismissRequest = { exportConfirm = false },
            title = { Text(CountdownExport.ACTION) },
            text = { Text(exportPreview) },
            confirmButton = {
                TextButton(onClick = {
                    exportConfirm = false
                    exportSaver.launch(CountdownExport.FILE_NAME)
                }) { Text(CountdownExport.CONFIRM) }
            },
            dismissButton = { TextButton(onClick = { exportConfirm = false }) { Text("取消") } },
        )
    }
}

@Composable
private fun CountdownCard(
    item: CountdownEntity,
    focused: Boolean,
    reminderOn: Boolean,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onDuplicate: () -> Unit,
    onTogglePin: () -> Unit,
) {
    val days = CountdownMath.daysBetween(item.eventAt, System.currentTimeMillis(), item.countDown, item.repeatYearly)
    GlassSurface(
        modifier = Modifier.fillMaxWidth(),
        tonal = if (focused) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surface,
        onClick = onEdit,
    ) {
        Box {
            val hasPhoto = item.backgroundPath != null
            if (hasPhoto) {
                AsyncImage(
                    model = File(item.backgroundPath),
                    contentDescription = null,
                    modifier = Modifier.fillMaxWidth().height(168.dp),
                    contentScale = ContentScale.Crop,
                )
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(168.dp)
                        .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.74f)),
                )
            }
            Column(Modifier.padding(16.dp)) {
                Text(item.title, style = MaterialTheme.typography.titleMedium)
                Text(
                    CountdownMath.wording(days, item.countDown),
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.secondary,
                )
                Text(
                    listOf(
                        if (item.pinned) "已置顶" else null,
                        if (item.repeatYearly) "每年重复" else "不重复",
                        if (reminderOn) "当天提醒" else null,
                    ).filterNotNull().joinToString(" · "),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row {
                    TextButton(onClick = onTogglePin) { Text(if (item.pinned) "取消置顶" else "置顶") }
                    TextButton(onClick = onDuplicate) { Text(CountdownDuplicate.ACTION) }
                    TextButton(onClick = onDelete) { Text("删除") }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CountdownEditor(
    container: AppContainer,
    existing: CountdownEntity?,
    error: String?,
    onError: (String?) -> Unit,
    onDismiss: () -> Unit,
) {
    var title by remember { mutableStateOf(existing?.title.orEmpty()) }
    var countDown by remember { mutableStateOf(existing?.countDown ?: true) }
    var yearly by remember { mutableStateOf(existing?.repeatYearly ?: false) }
    var pinned by remember { mutableStateOf(existing?.pinned ?: false) }
    var remindOnDay by remember { mutableStateOf(false) }
    LaunchedEffect(existing?.uuid) {
        remindOnDay = existing?.uuid?.let { container.repo.countdownReminder(it)?.enabled } == true
    }
    var bg by remember { mutableStateOf(existing?.backgroundPath) }
    var pendingBg by remember { mutableStateOf<ByteArray?>(null) }
    var eventAt by remember {
        mutableLongStateOf(
            existing?.eventAt ?: Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, 7) }.timeInMillis,
        )
    }
    var showDate by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) {
            val length = container.files.lengthOf(uri)
            if (length > app.superbook.notes.domain.Limits.MAX_IMAGE_BYTES) {
                onError("图片过大，请选择小于 ${app.superbook.notes.domain.Limits.MAX_IMAGE_BYTES / (1024 * 1024)} MB 的图片")
            } else {
                scope.launch {
                    runCatching {
                        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                            container.files.readUriCapped(uri, app.superbook.notes.domain.Limits.MAX_IMAGE_BYTES)
                        }
                    }.onSuccess { bytes ->
                        pendingBg = bytes
                        onError(null)
                    }.onFailure {
                        onError(it.message ?: "无法读取图片")
                    }
                }
            }
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "新的日子" else "编辑日子") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(title, { title = it }, label = { Text("名称") })
                TextButton(onClick = { showDate = true }) {
                    Text("日期 " + SimpleDateFormat("yyyy年M月d日", Locale.CHINA).format(Date(eventAt)))
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("倒计时", modifier = Modifier.weight(1f))
                    Switch(countDown, { countDown = it })
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("每年重复", modifier = Modifier.weight(1f))
                    Switch(yearly, { yearly = it })
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("置顶", modifier = Modifier.weight(1f))
                    Switch(pinned, { pinned = it })
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("当天提醒", modifier = Modifier.weight(1f))
                    Switch(remindOnDay, { remindOnDay = it })
                }
                Text(
                    "打开后，会在这一天上午尝试提醒。应用锁开启时，通知只显示通用标题。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FilterChip(
                    selected = pendingBg != null || bg != null,
                    onClick = { picker.launch("image/*") },
                    label = { Text(if (pendingBg != null || bg != null) "已选背景" else "自定义背景") },
                )
                if (error != null) Text(error, color = MaterialTheme.colorScheme.error)
            }
        },
        confirmButton = {
            TextButton(onClick = {
                scope.launch {
                    val storedBg = pendingBg?.let { bytes ->
                        val file = File(container.files.countdownBg, "${UUID.randomUUID()}.jpg")
                        file.writeBytes(bytes)
                        file.absolutePath
                    } ?: bg
                    val saved = CountdownEntity(
                        uuid = existing?.uuid ?: UUID.randomUUID().toString(),
                        title = title.ifBlank { "未命名日子" },
                        eventAt = eventAt,
                        countDown = countDown,
                        repeatYearly = yearly,
                        backgroundPath = storedBg,
                        createdAt = existing?.createdAt ?: System.currentTimeMillis(),
                        updatedAt = System.currentTimeMillis(),
                        pinned = pinned,
                    )
                    container.repo.upsertCountdown(saved)
                    val previous = container.repo.countdownReminder(saved.uuid)
                    val reminder = container.repo.setCountdownReminder(saved, remindOnDay)
                    if (reminder != null) {
                        container.scheduler.schedule(reminder)
                    } else {
                        previous?.let { container.scheduler.cancelWithSnooze(it.requestCode) }
                    }
                    onDismiss()
                }
            }) { Text("保存") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
    if (showDate) {
        val dateState = rememberDatePickerState(initialSelectedDateMillis = LocalDates.utcMidnightForLocalDate(eventAt))
        DatePickerDialog(
            onDismissRequest = { showDate = false },
            confirmButton = {
                TextButton(onClick = {
                    val picked = dateState.selectedDateMillis
                    if (picked != null) {
                        eventAt = LocalDates.localStartOfDayFromUtcDate(picked)
                    }
                    showDate = false
                }) { Text("确定") }
            },
            dismissButton = { TextButton(onClick = { showDate = false }) { Text("取消") } },
        ) { DatePicker(state = dateState) }
    }
}
