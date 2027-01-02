package app.superbook.notes.ui.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import coil.compose.AsyncImage
import coil.request.ImageRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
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
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import app.superbook.notes.AppContainer
import app.superbook.notes.data.crypto.CryptoEngine
import app.superbook.notes.data.db.ReminderEntity
import app.superbook.notes.data.prefs.AppSettings
import app.superbook.notes.data.repo.ReminderTypes
import app.superbook.notes.data.repo.RepeatRules
import app.superbook.notes.domain.AppLockPolicy
import app.superbook.notes.domain.BackupReminder
import app.superbook.notes.domain.Limits
import app.superbook.notes.domain.CountdownWidgetMath
import app.superbook.notes.domain.EditorLineSpacing
import app.superbook.notes.domain.EditorTextSize
import app.superbook.notes.domain.DefaultNewNoteNotebook
import app.superbook.notes.domain.CompletedTodoMove
import app.superbook.notes.domain.KeepScreenOn
import app.superbook.notes.domain.ListDensity
import app.superbook.notes.domain.ListTextSize
import app.superbook.notes.domain.ReminderSnooze
import app.superbook.notes.domain.LocalBackupNotice
import app.superbook.notes.domain.ReminderMath
import app.superbook.notes.domain.AllNotesMarkdownExport
import app.superbook.notes.domain.AllNotesMarkdownImport
import app.superbook.notes.domain.ArchiveExport
import app.superbook.notes.domain.CalendarWeekStart
import app.superbook.notes.domain.CountdownExport
import app.superbook.notes.domain.UnfinishedTodoExport
import app.superbook.notes.domain.UpcomingReminderExport
import app.superbook.notes.domain.CountdownExportItem
import app.superbook.notes.domain.CountdownImport
import app.superbook.notes.domain.FavoriteExport
import app.superbook.notes.domain.MarkdownCodec
import app.superbook.notes.domain.TemplateExport
import app.superbook.notes.domain.TemplateExportItem
import app.superbook.notes.domain.TemplateImport
import app.superbook.notes.domain.TagExport
import app.superbook.notes.domain.TagImport
import app.superbook.notes.domain.model.NoteDocument
import app.superbook.notes.export.MarkdownZipImporter
import app.superbook.notes.domain.SettingsSearch
import app.superbook.notes.domain.UnfinishedTodos
import app.superbook.notes.domain.SettingsSearchTarget
import app.superbook.notes.domain.WallpaperImages
import app.superbook.notes.export.MarkdownExporter
import app.superbook.notes.ui.components.LocalBackupNoticeBanner
import app.superbook.notes.ui.components.SearchBarField
import app.superbook.notes.reminder.ReminderDiagnostics
import app.superbook.notes.ui.lock.BiometricUnlock
import androidx.fragment.app.FragmentActivity
import app.superbook.notes.ui.components.PaperSwatchRow
import app.superbook.notes.ui.components.SettingsGroup
import app.superbook.notes.ui.components.SettingsRowDivider
import app.superbook.notes.ui.components.luminance
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.launch
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    container: AppContainer,
    onBack: () -> Unit,
    onTrash: () -> Unit,
    onArchive: () -> Unit = {},
    onBackup: () -> Unit,
    onMigrate: () -> Unit,
    onAccount: () -> Unit,
    onTags: () -> Unit = {},
    onTemplates: () -> Unit = {},
    onImportedNote: (String) -> Unit = {},
    onUnfinishedTodos: () -> Unit = {},
    onUpcomingReminders: () -> Unit = {},
) {
    val settings by container.settings.settings.collectAsState(initial = AppSettings())
    val countdowns by container.repo.countdowns().collectAsState(initial = emptyList())
    val notebooks by container.repo.notebooks().collectAsState(initial = emptyList())
    val account by container.account.state.collectAsState(initial = app.superbook.notes.account.AccountState())
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var lockDialog by remember { mutableStateOf(false) }
    var pin by remember { mutableStateOf("") }
    var currentPin by remember { mutableStateOf("") }
    var lockError by remember { mutableStateOf<String?>(null) }
    var lockEnabledNow by remember { mutableStateOf(false) }
    var disableLock by remember { mutableStateOf(false) }
    var timeoutChoice by remember { mutableIntStateOf(1) }
    var integrityText by remember { mutableStateOf<String?>(null) }
    var reminderDiag by remember { mutableStateOf<String?>(null) }
    var testReminderStatus by remember { mutableStateOf<String?>(null) }
    var tabError by remember { mutableStateOf<String?>(null) }
    var showDailyTime by remember { mutableStateOf(false) }
    var resumeTick by remember { mutableIntStateOf(0) }
    var wallpaperError by remember { mutableStateOf<String?>(null) }
    var settingsQuery by remember { mutableStateOf("") }
    var themeDialog by remember { mutableStateOf(false) }
    var reminderDialog by remember { mutableStateOf(false) }
    var markdownImportError by remember { mutableStateOf<String?>(null) }
    var zipImportStatus by remember { mutableStateOf<String?>(null) }
    var exportAllConfirm by remember { mutableStateOf(false) }
    var exportAllPreview by remember { mutableStateOf("") }
    var exportAllStatus by remember { mutableStateOf<String?>(null) }
    var exportCountdownConfirm by remember { mutableStateOf(false) }
    var exportCountdownPreview by remember { mutableStateOf("") }
    var exportCountdownStatus by remember { mutableStateOf<String?>(null) }
    var importCountdownStatus by remember { mutableStateOf<String?>(null) }
    var importCountdownError by remember { mutableStateOf<String?>(null) }
    var exportTemplateConfirm by remember { mutableStateOf(false) }
    var exportTemplatePreview by remember { mutableStateOf("") }
    var exportTemplateStatus by remember { mutableStateOf<String?>(null) }
    var importTemplateStatus by remember { mutableStateOf<String?>(null) }
    var importTemplateError by remember { mutableStateOf<String?>(null) }
    var exportTagConfirm by remember { mutableStateOf(false) }
    var exportTagPreview by remember { mutableStateOf("") }
    var exportTagStatus by remember { mutableStateOf<String?>(null) }
    var exportFavoriteConfirm by remember { mutableStateOf(false) }
    var exportFavoritePreview by remember { mutableStateOf("") }
    var exportFavoriteStatus by remember { mutableStateOf<String?>(null) }
    var exportArchivedConfirm by remember { mutableStateOf(false) }
    var exportArchivedPreview by remember { mutableStateOf("") }
    var exportArchivedStatus by remember { mutableStateOf<String?>(null) }
    var exportUnfinishedConfirm by remember { mutableStateOf(false) }
    var exportUnfinishedPreview by remember { mutableStateOf("") }
    var exportUnfinishedStatus by remember { mutableStateOf<String?>(null) }
    var exportUpcomingConfirm by remember { mutableStateOf(false) }
    var exportUpcomingPreview by remember { mutableStateOf("") }
    var exportUpcomingStatus by remember { mutableStateOf<String?>(null) }
    var importTagStatus by remember { mutableStateOf<String?>(null) }
    var importTagError by remember { mutableStateOf<String?>(null) }
    val exportAllSaver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                val tmp = java.io.File(container.files.exportDir, "superbook-all-notes.zip")
                val result = withContext(Dispatchers.IO) {
                    MarkdownExporter.writeAllNotesZip(container, tmp)
                }
                context.contentResolver.openOutputStream(uri)?.use { out -> tmp.inputStream().use { it.copyTo(out) } }
                    ?: error("无法写入所选位置")
                result
            }.onSuccess { result ->
                exportAllStatus = AllNotesMarkdownExport.resultMessage(result.exported, result.skippedLocked)
            }.onFailure {
                exportAllStatus = it.message ?: "无法导出全部笔记"
            }
        }
    }
    val exportCountdownSaver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(CountdownExport.MIME)) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                CountdownExport.refuseIfAppLocked(
                    container.settings.lockEnabled(),
                    container.session.appUnlocked,
                )?.let { error(it) }
                val items = container.repo.allCountdowns().map { item ->
                    CountdownExportItem(
                        title = item.title,
                        eventAt = item.eventAt,
                        repeatYearly = item.repeatYearly,
                        pinned = item.pinned,
                    )
                }
                if (items.isEmpty()) error(CountdownExport.EMPTY)
                val markdown = CountdownExport.markdown(items)
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(markdown.toByteArray(Charsets.UTF_8))
                    } ?: error(CountdownExport.WRITE_FAILED)
                }
                items.size
            }.onSuccess { count ->
                exportCountdownStatus = "${CountdownExport.SUCCESS} 共 $count 个。"
            }.onFailure {
                exportCountdownStatus = it.message ?: "无法导出倒数日"
            }
        }
    }
    val importCountdownPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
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
                importCountdownError = null
                importCountdownStatus = message
            }.onFailure {
                importCountdownStatus = null
                importCountdownError = it.message ?: CountdownImport.UNREADABLE
            }
        }
    }
    val exportTemplateSaver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(TemplateExport.MIME)) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                TemplateExport.refuseIfAppLocked(
                    container.settings.lockEnabled(),
                    container.session.appUnlocked,
                )?.let { error(it) }
                val items = container.repo.allTemplates().map { item ->
                    TemplateExportItem(
                        name = item.name,
                        body = MarkdownCodec.exportDocument(NoteDocument.parse(item.bodyJson)),
                        builtIn = item.builtIn,
                    )
                }
                if (items.isEmpty()) error(TemplateExport.EMPTY)
                val markdown = TemplateExport.markdown(items)
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(markdown.toByteArray(Charsets.UTF_8))
                    } ?: error(TemplateExport.WRITE_FAILED)
                }
                items.size
            }.onSuccess { count ->
                exportTemplateStatus = "${TemplateExport.SUCCESS} 共 $count 个。"
            }.onFailure {
                exportTemplateStatus = it.message ?: "无法导出模板"
            }
        }
    }
    val importTemplatePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                TemplateImport.refuseIfAppLocked(
                    container.settings.lockEnabled(),
                    container.session.appUnlocked,
                )?.let { error(it) }
                val length = container.files.lengthOf(uri)
                if (length > Limits.MAX_TEMPLATE_IMPORT_BYTES) error(TemplateImport.TOO_LARGE)
                val text = withContext(Dispatchers.IO) {
                    container.files.readUriCapped(uri, Limits.MAX_TEMPLATE_IMPORT_BYTES).toString(Charsets.UTF_8)
                }
                val parsed = TemplateImport.parse(text)
                if (parsed.items.isEmpty()) error(TemplateImport.EMPTY)
                val imported = container.repo.importTemplates(parsed.items)
                TemplateImport.resultMessage(imported, parsed.skipped)
            }.onSuccess { message ->
                importTemplateError = null
                importTemplateStatus = message
            }.onFailure {
                importTemplateStatus = null
                importTemplateError = it.message ?: TemplateImport.UNREADABLE
            }
        }
    }
    val exportArchivedSaver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(ArchiveExport.MIME)) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                ArchiveExport.refuseIfAppLocked(
                    container.settings.lockEnabled(),
                    container.session.appUnlocked,
                )?.let { error(it) }
                val plan = container.repo.archiveExportPlan()
                if (plan.items.isEmpty()) {
                    error(
                        if (plan.skippedLocked > 0) {
                            ArchiveExport.resultMessage(0, plan.skippedLocked)
                        } else {
                            ArchiveExport.EMPTY
                        },
                    )
                }
                val markdown = ArchiveExport.markdown(plan.items)
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(markdown.toByteArray(Charsets.UTF_8))
                    } ?: error(ArchiveExport.WRITE_FAILED)
                }
                plan
            }.onSuccess { plan ->
                exportArchivedStatus = ArchiveExport.resultMessage(plan.exported, plan.skippedLocked)
            }.onFailure {
                exportArchivedStatus = it.message ?: "无法导出已归档"
            }
        }
    }
    val exportUnfinishedSaver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(UnfinishedTodoExport.MIME)) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                UnfinishedTodoExport.refuseIfAppLocked(
                    container.settings.lockEnabled(),
                    container.session.appUnlocked,
                )?.let { error(it) }
                val plan = container.repo.unfinishedTodoExportPlan()
                if (plan.items.isEmpty()) error(UnfinishedTodoExport.EMPTY)
                val markdown = UnfinishedTodoExport.markdown(plan.items)
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(markdown.toByteArray(Charsets.UTF_8))
                    } ?: error(UnfinishedTodoExport.WRITE_FAILED)
                }
                plan
            }.onSuccess { plan ->
                exportUnfinishedStatus = UnfinishedTodoExport.resultMessage(plan.exported, plan.skippedLocked)
            }.onFailure {
                exportUnfinishedStatus = it.message ?: "无法导出未完成待办"
            }
        }
    }
    val exportUpcomingSaver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(UpcomingReminderExport.MIME)) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                UpcomingReminderExport.refuseIfAppLocked(
                    container.settings.lockEnabled(),
                    container.session.appUnlocked,
                )?.let { error(it) }
                val plan = container.repo.upcomingReminderExportPlan()
                if (plan.items.isEmpty()) error(UpcomingReminderExport.EMPTY)
                val markdown = UpcomingReminderExport.markdown(plan.items)
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(markdown.toByteArray(Charsets.UTF_8))
                    } ?: error(UpcomingReminderExport.WRITE_FAILED)
                }
                plan
            }.onSuccess { plan ->
                exportUpcomingStatus = UpcomingReminderExport.resultMessage(plan.exported)
            }.onFailure {
                exportUpcomingStatus = it.message ?: "无法导出即将到来的提醒"
            }
        }
    }
    val exportFavoriteSaver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(FavoriteExport.MIME)) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                FavoriteExport.refuseIfAppLocked(
                    container.settings.lockEnabled(),
                    container.session.appUnlocked,
                )?.let { error(it) }
                val plan = container.repo.favoriteExportPlan()
                if (plan.items.isEmpty()) error(FavoriteExport.EMPTY)
                val markdown = FavoriteExport.markdown(plan.items)
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(markdown.toByteArray(Charsets.UTF_8))
                    } ?: error(FavoriteExport.WRITE_FAILED)
                }
                plan
            }.onSuccess { plan ->
                exportFavoriteStatus = FavoriteExport.resultMessage(plan.exported, plan.skippedLocked)
            }.onFailure {
                exportFavoriteStatus = it.message ?: "无法导出收藏"
            }
        }
    }
    val exportTagSaver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(TagExport.MIME)) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                TagExport.refuseIfAppLocked(
                    container.settings.lockEnabled(),
                    container.session.appUnlocked,
                )?.let { error(it) }
                val items = container.repo.visibleTagExportItems()
                if (items.isEmpty()) error(TagExport.EMPTY)
                val markdown = TagExport.markdown(items)
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(markdown.toByteArray(Charsets.UTF_8))
                    } ?: error(TagExport.WRITE_FAILED)
                }
                items.size
            }.onSuccess { count ->
                exportTagStatus = "${TagExport.SUCCESS} 共 $count 个。"
            }.onFailure {
                exportTagStatus = it.message ?: "无法导出标签"
            }
        }
    }
    val importTagPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                TagImport.refuseIfAppLocked(
                    container.settings.lockEnabled(),
                    container.session.appUnlocked,
                )?.let { error(it) }
                val length = container.files.lengthOf(uri)
                if (length > Limits.MAX_TAG_IMPORT_BYTES) error(TagImport.TOO_LARGE)
                val text = withContext(Dispatchers.IO) {
                    container.files.readUriCapped(uri, Limits.MAX_TAG_IMPORT_BYTES).toString(Charsets.UTF_8)
                }
                val parsed = TagImport.parse(text)
                if (parsed.items.isEmpty()) error(TagImport.EMPTY)
                val result = container.repo.importTags(parsed.items)
                if (result.imported <= 0) error(TagImport.EMPTY)
                TagImport.resultMessage(result.imported, parsed.skipped, result.skippedExisting)
            }.onSuccess { message ->
                importTagError = null
                importTagStatus = message
            }.onFailure {
                importTagStatus = null
                importTagError = it.message ?: TagImport.UNREADABLE
            }
        }
    }
    val zipPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                AllNotesMarkdownImport.refuseIfAppLocked(
                    container.settings.lockEnabled(),
                    container.session.appUnlocked,
                )?.let { error(it) }
                val length = container.files.lengthOf(uri)
                if (length > Limits.MAX_MARKDOWN_ZIP_BYTES) error(AllNotesMarkdownImport.TOO_LARGE_ZIP)
                val tmp = java.io.File(container.files.exportDir, "superbook-import-notes.zip")
                withContext(Dispatchers.IO) {
                    val bytes = container.files.readUriCapped(uri, Limits.MAX_MARKDOWN_ZIP_BYTES)
                    tmp.parentFile?.mkdirs()
                    tmp.writeBytes(bytes)
                    MarkdownZipImporter.importZip(container, tmp)
                }
            }.onSuccess { result ->
                markdownImportError = null
                zipImportStatus = AllNotesMarkdownImport.resultMessage(result)
            }.onFailure {
                zipImportStatus = null
                markdownImportError = it.message ?: AllNotesMarkdownImport.UNREADABLE_ZIP
            }
        }
    }
    val markdownPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                val bytes = withContext(Dispatchers.IO) {
                    container.files.readUriCapped(uri, Limits.MAX_NOTE_CHARS.toLong() * 4)
                }
                val markdown = bytes.toString(Charsets.UTF_8)
                MarkdownExporter.importAsNewNote(container, markdown)
            }.onSuccess { note ->
                markdownImportError = null
                onImportedNote(note.uuid)
            }.onFailure {
                markdownImportError = it.message ?: "无法导入 Markdown"
            }
        }
    }
    val wallpaperFile = remember(settings.appBackgroundPath) {
        container.files.readableAppBackground(settings.appBackgroundPath)
    }
    val wallpaperPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val length = container.files.lengthOf(uri)
        if (length > Limits.MAX_IMAGE_BYTES) {
            wallpaperError = "图片过大，请选择小于 ${Limits.MAX_IMAGE_BYTES / (1024 * 1024)} MB 的图片"
            return@rememberLauncherForActivityResult
        }
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    val raw = container.files.readUriCapped(uri, Limits.MAX_IMAGE_BYTES)
                    val prepared = WallpaperImages.prepare(raw)
                    val path = container.files.writeAppBackground(prepared)
                    container.settings.setAppBackgroundPath(path)
                }
            }.onSuccess { wallpaperError = null }
                .onFailure { wallpaperError = it.message ?: "无法读取图片" }
        }
    }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) resumeTick++
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val notificationsOn = remember(resumeTick) { NotificationManagerCompat.from(context).areNotificationsEnabled() }
    val exactAllowed = remember(resumeTick) { container.scheduler.exactAlarmsAllowed() }
    LaunchedEffect(lockDialog) {
        if (!lockDialog) return@LaunchedEffect
        lockEnabledNow = container.settings.lockEnabled()
        timeoutChoice = container.settings.current().lockTimeoutMinutes
        lockError = null
        currentPin = ""
        pin = ""
        disableLock = false
    }
    app.superbook.notes.ui.components.SecondaryScaffold(title = "设置", onBack = onBack) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            SearchBarField(
                value = settingsQuery,
                onValueChange = { settingsQuery = it },
                placeholder = "搜索设置，例如提醒、备份、密码、主题、账号",
                modifier = Modifier.padding(horizontal = 16.dp),
            )
            if (LocalBackupNotice.shouldShow(settings.localBackupNoticeDismissed)) {
                LocalBackupNoticeBanner(
                    onDismiss = { scope.launch { container.settings.dismissLocalBackupNotice() } },
                    modifier = Modifier.padding(horizontal = 0.dp),
                )
            }
            val matches = SettingsSearch.search(settingsQuery)
            if (settingsQuery.isNotBlank()) {
                SettingsGroup(title = "搜索结果") {
                    Column {
                        if (matches.isEmpty()) {
                            Text(
                                "没有找到相关设置",
                                modifier = Modifier.padding(16.dp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        } else {
                            matches.forEachIndexed { index, item ->
                                if (index > 0) SettingsRowDivider()
                                SettingsNavRow(item.title) {
                                    when (item.target) {
                                        SettingsSearchTarget.ACCOUNT -> onAccount()
                                        SettingsSearchTarget.BACKUP -> onBackup()
                                        SettingsSearchTarget.PASSWORD -> lockDialog = true
                                        SettingsSearchTarget.THEME -> themeDialog = true
                                        SettingsSearchTarget.REMINDERS -> reminderDialog = true
                                        SettingsSearchTarget.UPCOMING_REMINDERS -> onUpcomingReminders()
                                        SettingsSearchTarget.TRASH -> onTrash()
                                        SettingsSearchTarget.ARCHIVE -> onArchive()
                                        SettingsSearchTarget.UNFINISHED_TODOS -> onUnfinishedTodos()
                                        SettingsSearchTarget.EXPORT_ALL_MARKDOWN -> settingsQuery = ""
                                        SettingsSearchTarget.EXPORT_COUNTDOWN -> settingsQuery = ""
                                        SettingsSearchTarget.IMPORT_COUNTDOWN -> settingsQuery = ""
                                        SettingsSearchTarget.EXPORT_TEMPLATES -> settingsQuery = ""
                                        SettingsSearchTarget.IMPORT_TEMPLATES -> settingsQuery = ""
                                        SettingsSearchTarget.EXPORT_TAGS -> settingsQuery = ""
                                        SettingsSearchTarget.IMPORT_TAGS -> settingsQuery = ""
                                        SettingsSearchTarget.EXPORT_FAVORITES -> settingsQuery = ""
                                        SettingsSearchTarget.EXPORT_ARCHIVED -> settingsQuery = ""
                                        SettingsSearchTarget.EXPORT_UNFINISHED_TODOS -> settingsQuery = ""
                                        SettingsSearchTarget.EXPORT_UPCOMING_REMINDERS -> settingsQuery = ""
                                        SettingsSearchTarget.CALENDAR_WEEK_START -> settingsQuery = ""
                                        SettingsSearchTarget.IMPORT_MARKDOWN_ZIP -> settingsQuery = ""
                                        SettingsSearchTarget.MIGRATE -> onMigrate()
                                        SettingsSearchTarget.TAGS -> onTags()
                                        SettingsSearchTarget.TEMPLATES -> onTemplates()
                                        SettingsSearchTarget.UPDATE -> settingsQuery = ""
                                        SettingsSearchTarget.WIDGETS -> settingsQuery = ""
                                        SettingsSearchTarget.EDITOR -> settingsQuery = ""
                                    }
                                }
                            }
                        }
                    }
                }
            }
            AppUpdateSection()

            SettingsGroup(title = "账号") {
                Column {
                    SettingsNavRow(
                        if (account.signedIn) account.email ?: "已登录" else "未登录",
                        onAccount,
                    )
                    SettingsRowDivider()
                    Text(
                        if (account.signedIn) {
                            "已登录。笔记仍保存在本机，云同步尚未开放。"
                        } else {
                            "登录是可选的。不登录也可以继续使用本机笔记。"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    )
                }
            }

            SettingsGroup(title = "外观") {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("显示模式", style = MaterialTheme.typography.bodyMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("system" to "跟随系统", "light" to "浅色", "dark" to "深色").forEach { (id, label) ->
                            FilterChip(
                                selected = settings.darkMode == id,
                                onClick = { scope.launch { container.settings.setDarkMode(id) } },
                                label = { Text(label) },
                            )
                        }
                    }
                    Text("列表密度", style = MaterialTheme.typography.bodyMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(ListDensity.COMFORTABLE to "舒适", ListDensity.COMPACT to "紧凑").forEach { (id, label) ->
                            FilterChip(
                                selected = ListDensity.normalize(settings.listDensity) == id,
                                onClick = { scope.launch { container.settings.setListDensity(id) } },
                                label = { Text(label) },
                            )
                        }
                    }
                    Text(
                        "舒适是当前默认间距。紧凑会让时间线和笔记本里的笔记卡片更紧一些。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text("列表文字大小", style = MaterialTheme.typography.bodyMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            ListTextSize.SMALL to "小",
                            ListTextSize.STANDARD to "标准",
                            ListTextSize.LARGE to "大",
                        ).forEach { (id, label) ->
                            FilterChip(
                                selected = ListTextSize.normalize(settings.listTextSize) == id,
                                onClick = { scope.launch { container.settings.setListTextSize(id) } },
                                label = { Text(label) },
                            )
                        }
                    }
                    Text(
                        "默认是标准，也就是当前列表文字大小。这项选择只影响时间线和笔记本里的笔记卡片，不改编辑器正文，并留在这台手机。锁定笔记的标题仍然隐藏。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(CalendarWeekStart.TITLE, style = MaterialTheme.typography.bodyMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(CalendarWeekStart.MONDAY, CalendarWeekStart.SUNDAY).forEach { id ->
                            FilterChip(
                                selected = CalendarWeekStart.normalize(settings.calendarWeekStart) == id,
                                onClick = { scope.launch { container.settings.setCalendarWeekStart(id) } },
                                label = { Text(CalendarWeekStart.label(id)) },
                            )
                        }
                    }
                    Text(
                        CalendarWeekStart.HINT,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text("默认纸张", style = MaterialTheme.typography.bodyMedium)
                    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
                    PaperSwatchRow(
                        selectedId = settings.defaultPaper,
                        dark = dark,
                        onSelect = { id -> scope.launch { container.settings.setDefaultPaper(id) } },
                    )
                    Text("自定义背景", style = MaterialTheme.typography.bodyMedium)
                    Text(
                        "从相册选一张照片作为整个应用的背景。照片会保存在本机，重启后仍然有效。文字和按钮会叠一层遮罩，方便阅读。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (wallpaperFile != null) {
                        AsyncImage(
                            model = ImageRequest.Builder(context)
                                .data(wallpaperFile)
                                .memoryCacheKey("${wallpaperFile.absolutePath}-${wallpaperFile.lastModified()}")
                                .diskCacheKey("${wallpaperFile.absolutePath}-${wallpaperFile.lastModified()}")
                                .build(),
                            contentDescription = "当前自定义背景",
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(120.dp)
                                .clip(RoundedCornerShape(16.dp)),
                            contentScale = ContentScale.Crop,
                        )
                    }
                    TextButton(
                        onClick = {
                            wallpaperError = null
                            wallpaperPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                            )
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text(if (wallpaperFile != null) "更换相册照片" else "从相册选择照片") }
                    if (wallpaperFile != null) {
                        TextButton(
                            onClick = {
                                scope.launch {
                                    withContext(Dispatchers.IO) {
                                        container.files.clearAppBackground()
                                        container.settings.setAppBackgroundPath(null)
                                    }
                                    wallpaperError = null
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text("恢复默认背景") }
                    }
                    if (wallpaperError != null) {
                        Text(wallpaperError!!, color = MaterialTheme.colorScheme.error)
                    }
                }
            }

            SettingsGroup(title = "编辑与主页") {
                Column {
                    SettingSwitch("首行缩进", settings.indentFirstLine) { scope.launch { container.settings.setIndent(it) } }
                    SettingsRowDivider()
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("编辑器文字大小", style = MaterialTheme.typography.bodyMedium)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(
                                EditorTextSize.SMALL to "小",
                                EditorTextSize.STANDARD to "标准",
                                EditorTextSize.LARGE to "大",
                            ).forEach { (id, label) ->
                                FilterChip(
                                    selected = EditorTextSize.normalize(settings.editorTextSize) == id,
                                    onClick = { scope.launch { container.settings.setEditorTextSize(id) } },
                                    label = { Text(label) },
                                )
                            }
                        }
                        Text(
                            "默认是标准，也就是当前正文大小。这项选择只影响编辑器正文，并留在这台手机。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    SettingsRowDivider()
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("编辑器行距", style = MaterialTheme.typography.bodyMedium)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(
                                EditorLineSpacing.COMPACT to "紧凑",
                                EditorLineSpacing.STANDARD to "标准",
                                EditorLineSpacing.LOOSE to "宽松",
                            ).forEach { (id, label) ->
                                FilterChip(
                                    selected = EditorLineSpacing.normalize(settings.editorLineSpacing) == id,
                                    onClick = { scope.launch { container.settings.setEditorLineSpacing(id) } },
                                    label = { Text(label) },
                                )
                            }
                        }
                        Text(
                            "默认是标准，也就是当前正文行距。这项选择和文字大小一起作用于编辑器正文，并留在这台手机。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    SettingsRowDivider()
                    SettingSwitch(CompletedTodoMove.TITLE, settings.moveCompletedTodosDown) {
                        scope.launch { container.settings.setMoveCompletedTodosDown(it) }
                    }
                    Text(
                        CompletedTodoMove.HINT,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                    )
                    SettingsRowDivider()
                    SettingSwitch(KeepScreenOn.TITLE, settings.keepScreenOnWhileWriting) {
                        scope.launch { container.settings.setKeepScreenOnWhileWriting(it) }
                    }
                    Text(
                        KeepScreenOn.HINT,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                    )
                    SettingsRowDivider()
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(DefaultNewNoteNotebook.TITLE, style = MaterialTheme.typography.bodyMedium)
                        Text(
                            DefaultNewNoteNotebook.HINT,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        val selectedDefault = DefaultNewNoteNotebook.selectedChoice(
                            settings.defaultNewNoteNotebook,
                            notebooks,
                        )
                        FilterChip(
                            selected = selectedDefault.isEmpty(),
                            onClick = {
                                scope.launch { container.settings.setDefaultNewNoteNotebook(null) }
                            },
                            label = { Text(DefaultNewNoteNotebook.UNCATEGORIZED_LABEL) },
                        )
                        notebooks.forEach { item ->
                            FilterChip(
                                selected = selectedDefault == item.uuid,
                                onClick = {
                                    scope.launch { container.settings.setDefaultNewNoteNotebook(item.uuid) }
                                },
                                label = { Text(DefaultNewNoteNotebook.pickerLabel(item)) },
                            )
                        }
                    }
                    SettingsRowDivider()
                    SettingSwitch("使用自定义签名", settings.useCustomSignature) { scope.launch { container.settings.setUseSignature(it) } }
                    SettingsRowDivider()
                    SettingSwitch("时间线", settings.showTimeline) { checked ->
                        scope.launch {
                            runCatching { container.settings.setTabs(checked, settings.showNotebooks, settings.showCountdown) }
                                .onFailure { tabError = it.message }
                        }
                    }
                    SettingsRowDivider()
                    SettingSwitch("笔记本", settings.showNotebooks) { checked ->
                        scope.launch {
                            runCatching { container.settings.setTabs(settings.showTimeline, checked, settings.showCountdown) }
                                .onFailure { tabError = it.message }
                        }
                    }
                    SettingsRowDivider()
                    SettingSwitch("倒数日", settings.showCountdown) { checked ->
                        scope.launch {
                            runCatching { container.settings.setTabs(settings.showTimeline, settings.showNotebooks, checked) }
                                .onFailure { tabError = it.message }
                        }
                    }
                    if (tabError != null) {
                        Text(
                            tabError!!,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(16.dp),
                        )
                    }
                    SettingsRowDivider()
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("倒数日小部件", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            "选择小部件显示哪一个倒数日。不选时，会优先显示已置顶的日子，再显示最近即将到来的日子。应用锁定时，小部件只显示已锁定。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        FilterChip(
                            selected = settings.countdownWidgetDefault.isEmpty(),
                            onClick = {
                                scope.launch {
                                    container.settings.setCountdownWidgetDefault(null)
                                    container.refreshWidgets()
                                }
                            },
                            label = { Text("自动选择") },
                        )
                        countdowns.forEach { item ->
                            FilterChip(
                                selected = settings.countdownWidgetDefault == item.uuid,
                                onClick = {
                                    scope.launch {
                                        container.settings.setCountdownWidgetDefault(item.uuid)
                                        container.refreshWidgets()
                                    }
                                },
                                label = { Text(item.title.ifBlank { "未命名日子" }) },
                            )
                        }
                    }
                    SettingsRowDivider()
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("笔记小部件", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            "选择小部件显示哪一个笔记本。不选时，会先显示置顶笔记，再显示最近更新的笔记。归档和回收站里的笔记不会出现。锁定的笔记本未解锁时，或应用锁定时，小部件只显示已锁定，不会露出笔记标题。选中的笔记本被删除后，会回到原来的显示方式。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        FilterChip(
                            selected = settings.notesWidgetDefault.isEmpty(),
                            onClick = {
                                scope.launch {
                                    container.settings.setNotesWidgetDefault(null)
                                    container.refreshWidgets()
                                }
                            },
                            label = { Text("自动选择") },
                        )
                        notebooks.forEach { item ->
                            FilterChip(
                                selected = settings.notesWidgetDefault == item.uuid,
                                onClick = {
                                    scope.launch {
                                        container.settings.setNotesWidgetDefault(item.uuid)
                                        container.refreshWidgets()
                                    }
                                },
                                label = { Text(item.name.ifBlank { "未命名笔记本" }) },
                            )
                        }
                    }
                }
            }

            SettingsGroup(title = "提醒") {
                Column {
                    SettingsNavRow(app.superbook.notes.domain.UpcomingReminders.ENTRY, onUpcomingReminders)
                    SettingsRowDivider()
                    SettingsNavRow(UpcomingReminderExport.ACTION) {
                        scope.launch {
                            UpcomingReminderExport.refuseIfAppLocked(
                                container.settings.lockEnabled(),
                                container.session.appUnlocked,
                            )?.let { message ->
                                exportUpcomingStatus = message
                                return@launch
                            }
                            val plan = container.repo.upcomingReminderExportPlan()
                            if (plan.items.isEmpty()) {
                                exportUpcomingStatus = UpcomingReminderExport.EMPTY
                            } else {
                                exportUpcomingPreview = UpcomingReminderExport.confirmBody(plan.exported)
                                exportUpcomingConfirm = true
                            }
                        }
                    }
                    Text(
                        UpcomingReminderExport.notice(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                    if (exportUpcomingStatus != null) {
                        Text(
                            exportUpcomingStatus!!,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                        )
                    }
                    SettingsRowDivider()
                    SettingSwitch("每日写作提醒", settings.dailyReminderEnabled) { enabled ->
                        scope.launch { applyDailyReminder(container, enabled, settings.dailyReminderHour, settings.dailyReminderMinute) }
                    }
                    if (settings.dailyReminderEnabled) {
                        TextButton(
                            onClick = { showDailyTime = true },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("提醒时间 %02d:%02d".format(settings.dailyReminderHour, settings.dailyReminderMinute))
                        }
                    }
                    if (!notificationsOn) {
                        Text(
                            "系统通知已关闭，提醒无法显示。",
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                        )
                        TextButton(onClick = {
                            val intent = android.content.Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                                putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, context.packageName)
                            }
                            context.startActivity(intent)
                        }, modifier = Modifier.fillMaxWidth()) { Text("打开通知设置") }
                    }
                    if (!exactAllowed) {
                        Text(
                            "未允许精确闹钟，提醒可能被系统推迟。",
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                        )
                        TextButton(onClick = {
                            container.scheduler.exactAlarmSettingsIntent()?.let { context.startActivity(it) }
                        }, modifier = Modifier.fillMaxWidth()) { Text("允许精确提醒") }
                    }
                    SettingsRowDivider()
                    Text(
                        "提醒状态检查",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                    Text(
                        reminderDiag ?: "点下面的按钮查看通知权限、提醒渠道、精确闹钟和下一条提醒时间。通知上可以选「${ReminderSnooze.ACTION_LABEL_TEN}」或「${ReminderSnooze.ACTION_LABEL_HOUR}」。稍后提醒安排成功也不保证一定送达。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                    )
                    TextButton(onClick = {
                        scope.launch {
                            val snap = ReminderDiagnostics.snapshot(
                                context,
                                container.repo,
                                container.scheduler,
                                settings.lastScheduleResult,
                                settings.lastScheduleAt.takeIf { it > 0L },
                            )
                            reminderDiag = buildString {
                                append(if (snap.notificationsAllowed) "通知权限：已允许" else "通知权限：未允许")
                                append('\n')
                                append(if (snap.channelEnabled) "提醒渠道：已启用" else "提醒渠道：已关闭")
                                append('\n')
                                append(if (snap.exactAlarmsAllowed) "精确闹钟：已允许" else "精确闹钟：未允许")
                                append('\n')
                                append("下一条提醒：${snap.nextReminderLabel()}")
                                append('\n')
                                append(if (snap.pendingReschedule) "有提醒需要重新安排" else "没有待重新登记的提醒")
                                append('\n')
                                append("最近安排结果：${snap.lastScheduleResult}")
                            }
                        }
                    }, modifier = Modifier.fillMaxWidth()) { Text("检查提醒状态") }
                    TextButton(onClick = {
                        val intent = android.content.Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                            putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, context.packageName)
                        }
                        context.startActivity(intent)
                    }, modifier = Modifier.fillMaxWidth()) { Text("打开系统通知设置") }
                    TextButton(onClick = {
                        container.scheduler.exactAlarmSettingsIntent()?.let { context.startActivity(it) }
                    }, modifier = Modifier.fillMaxWidth()) { Text("打开精确闹钟设置") }
                    TextButton(onClick = {
                        scope.launch {
                            testReminderStatus = container.scheduler.scheduleTestReminder()
                        }
                    }, modifier = Modifier.fillMaxWidth()) { Text("发送 1 分钟测试提醒") }
                    if (testReminderStatus != null) {
                        Text(
                            testReminderStatus!!,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                        )
                    }
                    TextButton(onClick = {
                        scope.launch {
                            container.scheduler.rescheduleAll()
                            testReminderStatus = container.settings.current().lastScheduleResult
                        }
                    }, modifier = Modifier.fillMaxWidth()) { Text("重新安排全部提醒") }
                }
            }

            SettingsGroup(title = "数据与安全") {
                Column {
                    SettingsNavRow("回收站", onTrash)
                    SettingsRowDivider()
                    SettingsNavRow("已归档", onArchive)
                    SettingsRowDivider()
                    SettingsNavRow(ArchiveExport.ACTION) {
                        scope.launch {
                            ArchiveExport.refuseIfAppLocked(
                                container.settings.lockEnabled(),
                                container.session.appUnlocked,
                            )?.let { message ->
                                exportArchivedStatus = message
                                return@launch
                            }
                            val plan = container.repo.archiveExportPlan()
                            if (plan.items.isEmpty()) {
                                exportArchivedStatus = if (plan.skippedLocked > 0) {
                                    ArchiveExport.resultMessage(0, plan.skippedLocked)
                                } else {
                                    ArchiveExport.EMPTY
                                }
                            } else {
                                exportArchivedPreview = ArchiveExport.confirmBody(plan.exported, plan.skippedLocked)
                                exportArchivedConfirm = true
                            }
                        }
                    }
                    Text(
                        ArchiveExport.notice(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                    if (exportArchivedStatus != null) {
                        Text(
                            exportArchivedStatus!!,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                        )
                    }
                    SettingsRowDivider()
                    SettingsNavRow(FavoriteExport.ACTION) {
                        scope.launch {
                            FavoriteExport.refuseIfAppLocked(
                                container.settings.lockEnabled(),
                                container.session.appUnlocked,
                            )?.let { message ->
                                exportFavoriteStatus = message
                                return@launch
                            }
                            val plan = container.repo.favoriteExportPlan()
                            if (plan.items.isEmpty()) {
                                exportFavoriteStatus = FavoriteExport.EMPTY
                            } else {
                                exportFavoritePreview = FavoriteExport.confirmBody(plan.exported, plan.skippedLocked)
                                exportFavoriteConfirm = true
                            }
                        }
                    }
                    Text(
                        FavoriteExport.notice(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                    if (exportFavoriteStatus != null) {
                        Text(
                            exportFavoriteStatus!!,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                        )
                    }
                    SettingsRowDivider()
                    SettingsNavRow(UnfinishedTodos.TITLE, onUnfinishedTodos)
                    SettingsRowDivider()
                    SettingsNavRow(UnfinishedTodoExport.ACTION) {
                        scope.launch {
                            UnfinishedTodoExport.refuseIfAppLocked(
                                container.settings.lockEnabled(),
                                container.session.appUnlocked,
                            )?.let { message ->
                                exportUnfinishedStatus = message
                                return@launch
                            }
                            val plan = container.repo.unfinishedTodoExportPlan()
                            if (plan.items.isEmpty()) {
                                exportUnfinishedStatus = UnfinishedTodoExport.EMPTY
                            } else {
                                exportUnfinishedPreview = UnfinishedTodoExport.confirmBody(plan.exported, plan.skippedLocked)
                                exportUnfinishedConfirm = true
                            }
                        }
                    }
                    Text(
                        UnfinishedTodoExport.notice(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                    if (exportUnfinishedStatus != null) {
                        Text(
                            exportUnfinishedStatus!!,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                        )
                    }
                    SettingsRowDivider()
                    SettingsNavRow("标签", onTags)
                    SettingsRowDivider()
                    SettingsNavRow(TagExport.ACTION) {
                        scope.launch {
                            TagExport.refuseIfAppLocked(
                                container.settings.lockEnabled(),
                                container.session.appUnlocked,
                            )?.let { message ->
                                exportTagStatus = message
                                return@launch
                            }
                            val count = container.repo.visibleTagExportItems().size
                            if (count <= 0) {
                                exportTagStatus = TagExport.EMPTY
                            } else {
                                exportTagPreview = TagExport.confirmBody(count)
                                exportTagConfirm = true
                            }
                        }
                    }
                    Text(
                        TagExport.notice(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                    if (exportTagStatus != null) {
                        Text(
                            exportTagStatus!!,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                        )
                    }
                    SettingsRowDivider()
                    SettingsNavRow(TagImport.ACTION) {
                        scope.launch {
                            TagImport.refuseIfAppLocked(
                                container.settings.lockEnabled(),
                                container.session.appUnlocked,
                            )?.let { message ->
                                importTagError = message
                                importTagStatus = null
                                return@launch
                            }
                            importTagError = null
                            importTagPicker.launch(TagImport.PICKER_TYPES)
                        }
                    }
                    Text(
                        TagImport.NOTICE,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                    if (importTagStatus != null) {
                        Text(
                            importTagStatus!!,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                        )
                    }
                    if (importTagError != null) {
                        Text(
                            importTagError!!,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                        )
                    }
                    SettingsRowDivider()
                    SettingsNavRow("笔记模板", onTemplates)
                    SettingsRowDivider()
                    SettingsNavRow(TemplateExport.ACTION) {
                        scope.launch {
                            TemplateExport.refuseIfAppLocked(
                                container.settings.lockEnabled(),
                                container.session.appUnlocked,
                            )?.let { message ->
                                exportTemplateStatus = message
                                return@launch
                            }
                            val count = container.repo.allTemplates().size
                            if (count <= 0) {
                                exportTemplateStatus = TemplateExport.EMPTY
                            } else {
                                exportTemplatePreview = TemplateExport.confirmBody(count)
                                exportTemplateConfirm = true
                            }
                        }
                    }
                    Text(
                        TemplateExport.notice(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                    if (exportTemplateStatus != null) {
                        Text(
                            exportTemplateStatus!!,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                        )
                    }
                    SettingsRowDivider()
                    SettingsNavRow(TemplateImport.ACTION) {
                        scope.launch {
                            TemplateImport.refuseIfAppLocked(
                                container.settings.lockEnabled(),
                                container.session.appUnlocked,
                            )?.let { message ->
                                importTemplateError = message
                                importTemplateStatus = null
                                return@launch
                            }
                            importTemplateError = null
                            importTemplatePicker.launch(TemplateImport.PICKER_TYPES)
                        }
                    }
                    Text(
                        TemplateImport.NOTICE,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                    if (importTemplateStatus != null) {
                        Text(
                            importTemplateStatus!!,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                        )
                    }
                    if (importTemplateError != null) {
                        Text(
                            importTemplateError!!,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                        )
                    }
                    SettingsRowDivider()
                    SettingsNavRow("本地备份与恢复", onBackup)
                    SettingsRowDivider()
                    SettingsNavRow("导入 Markdown 为新笔记") { markdownPicker.launch("text/*") }
                    Text(
                        MarkdownCodec.IMPORT_NOTICE + " " + MarkdownCodec.PRIVACY_NOTICE,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                    SettingsRowDivider()
                    SettingsNavRow(AllNotesMarkdownImport.ACTION) {
                        zipPicker.launch(arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream"))
                    }
                    Text(
                        AllNotesMarkdownImport.NOTICE,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                    if (zipImportStatus != null) {
                        Text(
                            zipImportStatus!!,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                        )
                    }
                    SettingsRowDivider()
                    SettingsNavRow(AllNotesMarkdownExport.ACTION) {
                        scope.launch {
                            val plan = MarkdownExporter.previewAllNotes(container)
                            exportAllPreview = AllNotesMarkdownExport.confirmBody(plan.skippedLocked)
                            exportAllConfirm = true
                        }
                    }
                    Text(
                        AllNotesMarkdownExport.LIVE_ONLY + " " + AllNotesMarkdownExport.NOT_BACKUP + " " + AllNotesMarkdownExport.LOCAL_ONLY + " " + AllNotesMarkdownExport.EXISTING_STAY,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                    if (exportAllStatus != null) {
                        Text(
                            exportAllStatus!!,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                        )
                    }
                    SettingsRowDivider()
                    SettingsNavRow(CountdownExport.ACTION) {
                        scope.launch {
                            CountdownExport.refuseIfAppLocked(
                                container.settings.lockEnabled(),
                                container.session.appUnlocked,
                            )?.let { message ->
                                exportCountdownStatus = message
                                return@launch
                            }
                            val count = container.repo.allCountdowns().size
                            if (count <= 0) {
                                exportCountdownStatus = CountdownExport.EMPTY
                            } else {
                                exportCountdownPreview = CountdownExport.confirmBody(count)
                                exportCountdownConfirm = true
                            }
                        }
                    }
                    Text(
                        CountdownExport.notice(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                    if (exportCountdownStatus != null) {
                        Text(
                            exportCountdownStatus!!,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                        )
                    }
                    SettingsRowDivider()
                    SettingsNavRow(CountdownImport.ACTION) {
                        scope.launch {
                            CountdownImport.refuseIfAppLocked(
                                container.settings.lockEnabled(),
                                container.session.appUnlocked,
                            )?.let { message ->
                                importCountdownError = message
                                importCountdownStatus = null
                                return@launch
                            }
                            importCountdownError = null
                            importCountdownPicker.launch(CountdownImport.PICKER_TYPES)
                        }
                    }
                    Text(
                        CountdownImport.NOTICE,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                    if (importCountdownStatus != null) {
                        Text(
                            importCountdownStatus!!,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                        )
                    }
                    if (importCountdownError != null) {
                        Text(
                            importCountdownError!!,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                        )
                    }
                    if (markdownImportError != null) {
                        Text(
                            markdownImportError!!,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                        )
                    }
                    BackupReminder.message(settings.lastSuccessfulBackupAt.takeIf { it > 0L })?.let { reminder ->
                        Text(
                            reminder,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        )
                    }
                    Text(
                        "自动备份默认关闭。可在本地备份页选择文件夹和恢复口令后开启每天或每周备份。丢失恢复口令将无法还原自动备份。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                    )
                    SettingsRowDivider()
                    SettingsNavRow("局域网迁移", onMigrate)
                    SettingsRowDivider()
                    TextButton(onClick = {
                        scope.launch {
                            val report = container.integrity.scan()
                            integrityText = report.chineseSummary()
                        }
                    }, modifier = Modifier.fillMaxWidth()) { Text("检查数据完整性") }
                    if (integrityText != null) {
                        Text(
                            integrityText!!,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        )
                    }
                    SettingsRowDivider()
                    SettingsNavRow("应用密码锁") { lockDialog = true }
                    if (settings.lockEnabled) {
                        SettingSwitch("指纹或面容解锁", settings.biometricUnlock) { enabled ->
                            scope.launch { container.settings.setBiometricUnlock(enabled) }
                        }
                        Text(
                            "生物识别只用于方便解锁，密码仍然可用。应用不会读取指纹或面容数据。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                        )
                    }
                }
            }

            Text(
                "笔记仅保存在本机，不含广告或统计。账号登录可选，云同步尚未开放。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
            )
        }
    }

    if (themeDialog) {
        AlertDialog(
            onDismissRequest = { themeDialog = false },
            title = { Text("主题") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("显示模式")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("system" to "跟随系统", "light" to "浅色", "dark" to "深色").forEach { (id, label) ->
                            FilterChip(
                                selected = settings.darkMode == id,
                                onClick = { scope.launch { container.settings.setDarkMode(id) } },
                                label = { Text(label) },
                            )
                        }
                    }
                    Text("默认纸张和自定义背景仍在设置页的外观分组里。", style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = { TextButton(onClick = { themeDialog = false }) { Text("关闭") } },
        )
    }
    if (reminderDialog) {
        AlertDialog(
            onDismissRequest = { reminderDialog = false },
            title = { Text("提醒") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("每日写作提醒、通知权限和精确闹钟都在设置页的提醒分组里。通知上可以稍后提醒，安排成功也不保证一定送达。")
                    SettingSwitch("每日写作提醒", settings.dailyReminderEnabled) { enabled ->
                        scope.launch { applyDailyReminder(container, enabled, settings.dailyReminderHour, settings.dailyReminderMinute) }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { reminderDialog = false }) { Text("关闭") } },
        )
    }
    if (lockDialog) {
        AlertDialog(
            onDismissRequest = { lockDialog = false },
            title = { Text("应用密码锁") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("离开应用后，超过所选时间需要重新输入密码。")
                    Text(AppLockPolicy.FORGET_WARNING, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(0 to "立即", 1 to "1 分钟", 5 to "5 分钟").forEach { (minutes, label) ->
                            FilterChip(selected = timeoutChoice == minutes, onClick = { timeoutChoice = minutes }, label = { Text(label) })
                        }
                    }
                    if (lockEnabledNow) {
                        OutlinedTextField(
                            currentPin,
                            { currentPin = it; lockError = null },
                            label = { Text("当前密码") },
                            visualTransformation = PasswordVisualTransformation(),
                        )
                    }
                    if (lockEnabledNow) {
                        SettingSwitch("关闭应用锁", disableLock) { disableLock = it }
                    }
                    if (!disableLock) {
                        OutlinedTextField(
                            pin,
                            { pin = it; lockError = null },
                            label = { Text(if (lockEnabledNow) "新密码至少 6 位" else "密码至少 6 位") },
                            visualTransformation = PasswordVisualTransformation(),
                        )
                    }
                    if (lockError != null) Text(lockError!!, color = MaterialTheme.colorScheme.error)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        if (lockEnabledNow) {
                            val material = container.settings.lockMaterial()
                            val salt = material?.first?.let { android.util.Base64.decode(it, android.util.Base64.NO_WRAP) }
                            val hash = material?.second?.let { android.util.Base64.decode(it, android.util.Base64.NO_WRAP) }
                            val ok = salt != null && hash != null &&
                                CryptoEngine.passwordMatches(currentPin.toCharArray(), salt, hash)
                            if (!ok) {
                                lockError = "当前密码不正确"
                                return@launch
                            }
                            if (disableLock) {
                                if (!AppLockPolicy.canDisable(true, true)) {
                                    lockError = "当前密码不正确"
                                    return@launch
                                }
                                container.settings.clearLock()
                            } else {
                                val error = AppLockPolicy.newPasswordError(pin)
                                if (error != null) {
                                    lockError = error
                                    return@launch
                                }
                                saveAppLock(container, pin)
                            }
                        } else {
                            val error = AppLockPolicy.newPasswordError(pin)
                            if (error != null) {
                                lockError = "密码至少 6 位"
                                return@launch
                            }
                            saveAppLock(container, pin)
                        }
                        container.settings.setLockTimeout(timeoutChoice)
                        pin = ""
                        currentPin = ""
                        lockDialog = false
                    }
                }) { Text("保存") }
            },
            dismissButton = { TextButton(onClick = { lockDialog = false }) { Text("取消") } },
        )
    }
    if (showDailyTime) {
        val timeState = rememberTimePickerState(
            initialHour = settings.dailyReminderHour,
            initialMinute = settings.dailyReminderMinute,
            is24Hour = true,
        )
        AlertDialog(
            onDismissRequest = { showDailyTime = false },
            title = { Text("每日提醒时间") },
            text = { TimePicker(state = timeState) },
            confirmButton = {
                TextButton(onClick = {
                    val hour = timeState.hour
                    val minute = timeState.minute
                    showDailyTime = false
                    scope.launch { applyDailyReminder(container, true, hour, minute) }
                }) { Text("保存") }
            },
            dismissButton = { TextButton(onClick = { showDailyTime = false }) { Text("取消") } },
        )
    }
    if (exportAllConfirm) {
        AlertDialog(
            onDismissRequest = { exportAllConfirm = false },
            title = { Text(AllNotesMarkdownExport.ACTION) },
            text = { Text(exportAllPreview) },
            confirmButton = {
                TextButton(onClick = {
                    exportAllConfirm = false
                    exportAllSaver.launch("superbook-notes-markdown.zip")
                }) { Text(AllNotesMarkdownExport.CONFIRM) }
            },
            dismissButton = { TextButton(onClick = { exportAllConfirm = false }) { Text("取消") } },
        )
    }
    if (exportCountdownConfirm) {
        AlertDialog(
            onDismissRequest = { exportCountdownConfirm = false },
            title = { Text(CountdownExport.ACTION) },
            text = { Text(exportCountdownPreview) },
            confirmButton = {
                TextButton(onClick = {
                    exportCountdownConfirm = false
                    exportCountdownSaver.launch(CountdownExport.FILE_NAME)
                }) { Text(CountdownExport.CONFIRM) }
            },
            dismissButton = { TextButton(onClick = { exportCountdownConfirm = false }) { Text("取消") } },
        )
    }
    if (exportTemplateConfirm) {
        AlertDialog(
            onDismissRequest = { exportTemplateConfirm = false },
            title = { Text(TemplateExport.ACTION) },
            text = { Text(exportTemplatePreview) },
            confirmButton = {
                TextButton(onClick = {
                    exportTemplateConfirm = false
                    exportTemplateSaver.launch(TemplateExport.FILE_NAME)
                }) { Text(TemplateExport.CONFIRM) }
            },
            dismissButton = { TextButton(onClick = { exportTemplateConfirm = false }) { Text("取消") } },
        )
    }
    if (exportTagConfirm) {
        AlertDialog(
            onDismissRequest = { exportTagConfirm = false },
            title = { Text(TagExport.ACTION) },
            text = { Text(exportTagPreview) },
            confirmButton = {
                TextButton(onClick = {
                    exportTagConfirm = false
                    exportTagSaver.launch(TagExport.FILE_NAME)
                }) { Text(TagExport.CONFIRM) }
            },
            dismissButton = { TextButton(onClick = { exportTagConfirm = false }) { Text("取消") } },
        )
    }
    if (exportFavoriteConfirm) {
        AlertDialog(
            onDismissRequest = { exportFavoriteConfirm = false },
            title = { Text(FavoriteExport.ACTION) },
            text = { Text(exportFavoritePreview) },
            confirmButton = {
                TextButton(onClick = {
                    exportFavoriteConfirm = false
                    exportFavoriteSaver.launch(FavoriteExport.FILE_NAME)
                }) { Text(FavoriteExport.CONFIRM) }
            },
            dismissButton = { TextButton(onClick = { exportFavoriteConfirm = false }) { Text("取消") } },
        )
    }
    if (exportArchivedConfirm) {
        AlertDialog(
            onDismissRequest = { exportArchivedConfirm = false },
            title = { Text(ArchiveExport.ACTION) },
            text = { Text(exportArchivedPreview) },
            confirmButton = {
                TextButton(onClick = {
                    exportArchivedConfirm = false
                    exportArchivedSaver.launch(ArchiveExport.FILE_NAME)
                }) { Text(ArchiveExport.CONFIRM) }
            },
            dismissButton = { TextButton(onClick = { exportArchivedConfirm = false }) { Text("取消") } },
        )
    }
    if (exportUnfinishedConfirm) {
        AlertDialog(
            onDismissRequest = { exportUnfinishedConfirm = false },
            title = { Text(UnfinishedTodoExport.ACTION) },
            text = { Text(exportUnfinishedPreview) },
            confirmButton = {
                TextButton(onClick = {
                    exportUnfinishedConfirm = false
                    exportUnfinishedSaver.launch(UnfinishedTodoExport.FILE_NAME)
                }) { Text(UnfinishedTodoExport.CONFIRM) }
            },
            dismissButton = { TextButton(onClick = { exportUnfinishedConfirm = false }) { Text("取消") } },
        )
    }
    if (exportUpcomingConfirm) {
        AlertDialog(
            onDismissRequest = { exportUpcomingConfirm = false },
            title = { Text(UpcomingReminderExport.ACTION) },
            text = { Text(exportUpcomingPreview) },
            confirmButton = {
                TextButton(onClick = {
                    exportUpcomingConfirm = false
                    exportUpcomingSaver.launch(UpcomingReminderExport.FILE_NAME)
                }) { Text(UpcomingReminderExport.CONFIRM) }
            },
            dismissButton = { TextButton(onClick = { exportUpcomingConfirm = false }) { Text("取消") } },
        )
    }
}

private suspend fun saveAppLock(container: AppContainer, pin: String) {
    val salt = CryptoEngine.newSalt()
    val hash = CryptoEngine.hashPassword(pin.toCharArray(), salt)
    container.settings.saveLock(
        android.util.Base64.encodeToString(salt, android.util.Base64.NO_WRAP),
        android.util.Base64.encodeToString(hash, android.util.Base64.NO_WRAP),
    )
    container.session.unlockApp()
}

private suspend fun applyDailyReminder(container: AppContainer, enabled: Boolean, hour: Int, minute: Int) {
    container.settings.setDailyReminder(enabled, hour, minute)
    val existing = container.repo.dailyReminder()
    if (enabled) {
        val reminder = ReminderEntity(
            uuid = existing?.uuid ?: UUID.randomUUID().toString(),
            noteUuid = null,
            type = ReminderTypes.DAILY_WRITE,
            eventAt = ReminderMath.nextDaily(hour, minute),
            leadTimeMinutes = 0,
            repeatRule = RepeatRules.DAILY,
            enabled = true,
            requestCode = ReminderMath.DAILY_REQUEST_CODE,
            updatedAt = System.currentTimeMillis(),
        )
        container.repo.upsertReminder(reminder)
        container.scheduler.schedule(reminder)
    } else if (existing != null) {
        container.repo.upsertReminder(existing.copy(enabled = false, updatedAt = System.currentTimeMillis()))
        container.scheduler.cancelWithSnooze(existing.requestCode)
    }
}

@Composable
private fun SettingsNavRow(label: String, onClick: () -> Unit) {
    TextButton(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.bodyLarge)
            Text("›", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun SettingSwitch(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        Switch(checked, onChange)
    }
}