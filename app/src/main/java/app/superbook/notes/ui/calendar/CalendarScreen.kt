package app.superbook.notes.ui.calendar

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.superbook.notes.AppContainer
import app.superbook.notes.data.db.NoteEntity
import app.superbook.notes.data.prefs.AppSettings
import app.superbook.notes.domain.CalendarDayExport
import app.superbook.notes.domain.CalendarMonthExport
import app.superbook.notes.domain.CalendarMonthJump
import app.superbook.notes.domain.CalendarNoteStamp
import app.superbook.notes.domain.CalendarNotes
import app.superbook.notes.domain.CalendarTimeMode
import app.superbook.notes.domain.CalendarWeekStart
import app.superbook.notes.ui.components.EmptyStateMotion
import app.superbook.notes.ui.components.SecondaryScaffold
import app.superbook.notes.ui.home.NoteCard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Calendar
import java.util.TimeZone

@OptIn(androidx.compose.animation.ExperimentalSharedTransitionApi::class)
@Composable
fun CalendarScreen(
    container: AppContainer,
    onBack: () -> Unit,
    onOpen: (String) -> Unit,
    onCreated: (String) -> Unit,
) {
    val zone = remember { TimeZone.getDefault() }
    val settings by container.settings.settings.collectAsState(initial = AppSettings())
    val weekStart = CalendarWeekStart.normalize(settings.calendarWeekStart)
    val today = remember { Calendar.getInstance(zone) }
    var year by remember { mutableIntStateOf(today.get(Calendar.YEAR)) }
    var month by remember { mutableIntStateOf(today.get(Calendar.MONTH) + 1) }
    var selectedDay by remember { mutableIntStateOf(today.get(Calendar.DAY_OF_MONTH)) }
    var mode by remember { mutableStateOf(CalendarTimeMode.UPDATED) }
    var jumpOpen by remember { mutableStateOf(false) }
    var jumpYear by remember { mutableStateOf("") }
    var jumpMonth by remember { mutableIntStateOf(1) }
    var jumpError by remember { mutableStateOf<String?>(null) }
    var stamps by remember { mutableStateOf<List<CalendarNoteStamp>>(emptyList()) }
    var dayNotes by remember { mutableStateOf<List<NoteEntity>>(emptyList()) }
    var notebooks by remember { mutableStateOf(emptyMap<String, String>()) }
    var todoProgress by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var exportConfirm by remember { mutableStateOf(false) }
    var exportPreview by remember { mutableStateOf("") }
    var monthExportConfirm by remember { mutableStateOf(false) }
    var monthExportPreview by remember { mutableStateOf("") }
    var exportStatus by remember { mutableStateOf<String?>(null) }
    var exportStatusError by remember { mutableStateOf(true) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val yearNow = rememberUpdatedState(year)
    val monthNow = rememberUpdatedState(month)
    val dayNow = rememberUpdatedState(selectedDay)
    val modeNow = rememberUpdatedState(mode)

    val exportSaver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(CalendarDayExport.MIME)) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                CalendarDayExport.refuseIfAppLocked(
                    container.settings.lockEnabled(),
                    container.session.appUnlocked,
                )?.let { error(it) }
                val plan = container.repo.calendarDayExportPlan(yearNow.value, monthNow.value, dayNow.value, modeNow.value, zone)
                if (plan.items.isEmpty()) {
                    error(
                        if (plan.skippedLocked > 0) {
                            CalendarDayExport.resultMessage(0, plan.skippedLocked)
                        } else {
                            CalendarDayExport.EMPTY
                        },
                    )
                }
                val markdown = CalendarDayExport.markdown(plan.items, plan.year, plan.month, plan.day, plan.mode)
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(markdown.toByteArray(Charsets.UTF_8))
                    } ?: error(CalendarDayExport.WRITE_FAILED)
                }
                plan
            }.onSuccess { plan ->
                exportStatusError = false
                exportStatus = CalendarDayExport.resultMessage(plan.exported, plan.skippedLocked)
            }.onFailure {
                exportStatusError = true
                exportStatus = it.message ?: "无法导出这一天"
            }
        }
    }

    val monthExportSaver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(CalendarMonthExport.MIME)) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                CalendarMonthExport.refuseIfAppLocked(
                    container.settings.lockEnabled(),
                    container.session.appUnlocked,
                )?.let { error(it) }
                val plan = container.repo.calendarMonthExportPlan(yearNow.value, monthNow.value, modeNow.value, zone)
                if (plan.items.isEmpty()) {
                    error(
                        if (plan.skippedLocked > 0) {
                            CalendarMonthExport.resultMessage(0, plan.skippedLocked)
                        } else {
                            CalendarMonthExport.EMPTY
                        },
                    )
                }
                val markdown = CalendarMonthExport.markdown(plan.items, plan.year, plan.month, plan.mode)
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(markdown.toByteArray(Charsets.UTF_8))
                    } ?: error(CalendarMonthExport.WRITE_FAILED)
                }
                plan
            }.onSuccess { plan ->
                exportStatusError = false
                exportStatus = CalendarMonthExport.resultMessage(plan.exported, plan.skippedLocked)
            }.onFailure {
                exportStatusError = true
                exportStatus = it.message ?: "无法导出这个月"
            }
        }
    }

    suspend fun reload() {
        val pairs = container.repo.calendarNotes(mode)
        stamps = pairs.map { (note, visible) ->
            CalendarNoteStamp(note.uuid, note.createdAt, note.updatedAt, visible)
        }
        dayNotes = container.repo.notesOnCalendarDay(year, month, selectedDay, mode)
        notebooks = container.repo.allNotebooks().associate { it.uuid to it.name }
        todoProgress = dayNotes.mapNotNull { note ->
            app.superbook.notes.ui.home.noteTodoProgress(container, note)?.let { note.uuid to it }
        }.toMap()
    }

    LaunchedEffect(year, month, selectedDay, mode) { reload() }

    val marks = remember(stamps, year, month, mode) {
        CalendarNotes.monthMarks(stamps, year, month, mode, zone).associate { it.day to it.count }
    }
    val days = CalendarNotes.daysInMonth(year, month, zone)
    val lead = CalendarNotes.weekdayOfFirst(year, month, zone, weekStart)

    SecondaryScaffold(
        title = "日历",
        onBack = onBack,
        actions = {
            TextButton(onClick = {
                scope.launch {
                    val note = container.repo.createNoteForDay(year, month, selectedDay)
                    onCreated(note.uuid)
                }
            }) { Text("新建") }
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = {
                    if (month == 1) {
                        month = 12
                        year -= 1
                    } else month -= 1
                    selectedDay = 1
                }) { Text("上月") }
                Text(
                    "${year}年${month}月",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = {
                    val current = CalendarNotes.today(zone = zone)
                    year = current.year
                    month = current.month
                    selectedDay = current.day
                }) { Text(CalendarNotes.TODAY) }
                TextButton(onClick = {
                    if (month == 12) {
                        month = 1
                        year += 1
                    } else month += 1
                    selectedDay = 1
                }) { Text("下月") }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = {
                    jumpYear = year.toString()
                    jumpMonth = month
                    jumpError = null
                    jumpOpen = true
                }) { Text(CalendarMonthJump.ACTION) }
                TextButton(onClick = {
                    scope.launch {
                        CalendarMonthExport.refuseIfAppLocked(
                            container.settings.lockEnabled(),
                            container.session.appUnlocked,
                        )?.let { message ->
                            exportStatusError = true
                            exportStatus = message
                            return@launch
                        }
                        val plan = container.repo.calendarMonthExportPlan(year, month, mode, zone)
                        if (plan.items.isEmpty()) {
                            exportStatusError = true
                            exportStatus = if (plan.skippedLocked > 0) {
                                CalendarMonthExport.resultMessage(0, plan.skippedLocked)
                            } else {
                                CalendarMonthExport.EMPTY
                            }
                        } else {
                            monthExportPreview = CalendarMonthExport.confirmBody(
                                plan.exported,
                                plan.year,
                                plan.month,
                                plan.mode,
                                plan.skippedLocked,
                            )
                            monthExportConfirm = true
                        }
                    }
                }) { Text(CalendarMonthExport.ACTION) }
            }
            Text(
                CalendarMonthExport.notice(),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = mode == CalendarTimeMode.CREATED, onClick = { mode = CalendarTimeMode.CREATED }, label = { Text("创建时间") })
                FilterChip(selected = mode == CalendarTimeMode.UPDATED, onClick = { mode = CalendarTimeMode.UPDATED }, label = { Text("更新时间") })
            }
            Text(
                "按手机本地时区显示。锁定的加密笔记本不会显示标题。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 8.dp),
            )
            Row(Modifier.fillMaxWidth()) {
                CalendarWeekStart.headerLabels(weekStart).forEach { label ->
                    Text(label, modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            val cells = lead + days
            val rows = (cells + 6) / 7
            Column {
                repeat(rows) { row ->
                    Row(Modifier.fillMaxWidth()) {
                        repeat(7) { col ->
                            val index = row * 7 + col
                            val day = index - lead + 1
                            Box(
                                Modifier
                                    .weight(1f)
                                    .aspectRatio(1f)
                                    .padding(2.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (day == selectedDay && day in 1..days) MaterialTheme.colorScheme.secondary.copy(alpha = 0.18f)
                                        else MaterialTheme.colorScheme.surface.copy(alpha = 0f),
                                    )
                                    .then(if (day in 1..days) Modifier.clickable { selectedDay = day } else Modifier),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (day in 1..days) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text("$day")
                                        val count = marks[day] ?: 0
                                        if (count > 0) {
                                            Text(
                                                "$count",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.primary,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("${month}月${selectedDay}日", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                TextButton(onClick = {
                    scope.launch {
                        CalendarDayExport.refuseIfAppLocked(
                            container.settings.lockEnabled(),
                            container.session.appUnlocked,
                        )?.let { message ->
                            exportStatusError = true
                            exportStatus = message
                            return@launch
                        }
                        val plan = container.repo.calendarDayExportPlan(year, month, selectedDay, mode, zone)
                        if (plan.items.isEmpty()) {
                            exportStatusError = true
                            exportStatus = if (plan.skippedLocked > 0) {
                                CalendarDayExport.resultMessage(0, plan.skippedLocked)
                            } else {
                                CalendarDayExport.EMPTY
                            }
                        } else {
                            exportPreview = CalendarDayExport.confirmBody(
                                plan.exported,
                                plan.year,
                                plan.month,
                                plan.day,
                                plan.mode,
                                plan.skippedLocked,
                            )
                            exportConfirm = true
                        }
                    }
                }) { Text(CalendarDayExport.ACTION) }
            }
            Text(
                CalendarDayExport.notice(),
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
            if (dayNotes.isEmpty()) {
                EmptyStateMotion("这一天还没有笔记", "可以点右上角为这一天新建。", Modifier.weight(1f))
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(dayNotes, key = { it.uuid }) { note ->
                        NoteCard(
                            note = note,
                            notebookName = notebooks[note.notebookUuid],
                            title = container.repo.displayTitle(note),
                            onOpen = onOpen,
                            container = container,
                            todoProgress = todoProgress[note.uuid],
                        )
                    }
                }
            }
        }
    }
    if (jumpOpen) {
        AlertDialog(
            onDismissRequest = {
                jumpOpen = false
                jumpError = null
            },
            title = { Text(CalendarMonthJump.ACTION) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = jumpYear,
                        onValueChange = {
                            jumpYear = it
                            jumpError = null
                        },
                        label = { Text(CalendarMonthJump.YEAR_LABEL) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    )
                    Text(CalendarMonthJump.MONTH_LABEL, style = MaterialTheme.typography.bodySmall)
                    Row(
                        Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        (1..12).forEach { value ->
                            FilterChip(
                                selected = jumpMonth == value,
                                onClick = {
                                    jumpMonth = value
                                    jumpError = null
                                },
                                label = { Text("${value}月") },
                            )
                        }
                    }
                    if (jumpError != null) {
                        Text(jumpError!!, color = MaterialTheme.colorScheme.error)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val jumped = CalendarMonthJump.apply(
                        yearRaw = jumpYear,
                        monthRaw = jumpMonth.toString(),
                        today = CalendarNotes.today(zone = zone),
                    )
                    if (jumped == null) {
                        jumpError = CalendarMonthJump.INVALID
                    } else {
                        year = jumped.year
                        month = jumped.month
                        selectedDay = jumped.selectedDay
                        jumpOpen = false
                        jumpError = null
                    }
                }) { Text(CalendarMonthJump.CONFIRM) }
            },
            dismissButton = {
                TextButton(onClick = {
                    jumpOpen = false
                    jumpError = null
                }) { Text(CalendarMonthJump.CANCEL) }
            },
        )
    }
    if (exportConfirm) {
        AlertDialog(
            onDismissRequest = { exportConfirm = false },
            title = { Text(CalendarDayExport.ACTION) },
            text = { Text(exportPreview) },
            confirmButton = {
                TextButton(onClick = {
                    exportConfirm = false
                    exportSaver.launch(CalendarDayExport.FILE_NAME)
                }) { Text(CalendarDayExport.CONFIRM) }
            },
            dismissButton = { TextButton(onClick = { exportConfirm = false }) { Text("取消") } },
        )
    }
    if (monthExportConfirm) {
        AlertDialog(
            onDismissRequest = { monthExportConfirm = false },
            title = { Text(CalendarMonthExport.ACTION) },
            text = { Text(monthExportPreview) },
            confirmButton = {
                TextButton(onClick = {
                    monthExportConfirm = false
                    monthExportSaver.launch(CalendarMonthExport.FILE_NAME)
                }) { Text(CalendarMonthExport.CONFIRM) }
            },
            dismissButton = { TextButton(onClick = { monthExportConfirm = false }) { Text("取消") } },
        )
    }
}
