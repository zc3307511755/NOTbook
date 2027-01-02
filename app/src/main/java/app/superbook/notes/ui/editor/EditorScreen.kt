package app.superbook.notes.ui.editor

import android.Manifest
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Paint
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Redo
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.outlined.CheckBox
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextIndent
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import app.superbook.notes.AppContainer
import app.superbook.notes.data.db.ReminderEntity
import app.superbook.notes.data.prefs.AppSettings
import app.superbook.notes.data.repo.RepeatRules
import app.superbook.notes.domain.BlockOrder
import app.superbook.notes.domain.NoteFindReplace
import app.superbook.notes.domain.NoteHistory
import app.superbook.notes.domain.EditorLineSpacing
import app.superbook.notes.domain.EditorTextSize
import app.superbook.notes.domain.KeepScreenOn
import app.superbook.notes.domain.ReadingMode
import app.superbook.notes.ui.components.TagChip
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import app.superbook.notes.domain.Limits
import app.superbook.notes.domain.MarkdownLink
import app.superbook.notes.domain.MarkdownLinks
import app.superbook.notes.domain.model.AttachmentKind
import app.superbook.notes.domain.model.NoteBlock
import app.superbook.notes.ui.components.PaperSwatchRow
import app.superbook.notes.ui.components.SearchBarField
import app.superbook.notes.domain.NotePlainCopy
import app.superbook.notes.domain.NotePrintPlan
import app.superbook.notes.domain.PdfExportDecision
import app.superbook.notes.export.AttachmentExporter
import app.superbook.notes.export.MarkdownExporter
import app.superbook.notes.export.NotePrinter
import app.superbook.notes.export.PdfExporter
import app.superbook.notes.domain.MarkdownCodec
import app.superbook.notes.domain.MarkdownTable
import app.superbook.notes.speech.OnDeviceSpeech
import app.superbook.notes.ui.share.ShareNote
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.activity.result.contract.ActivityResultContracts.OpenDocumentTree
import android.speech.RecognizerIntent
import app.superbook.notes.ui.theme.Papers
import coil.request.ImageRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalSharedTransitionApi::class, ExperimentalLayoutApi::class)
@Composable
fun EditorScreen(
    container: AppContainer,
    noteId: String,
    startMode: String,
    startQuery: String = "",
    onBack: () -> Unit,
    onOpenCopy: (String) -> Unit = {},
    sharedTransitionScope: SharedTransitionScope? = null,
    animatedVisibilityScope: AnimatedVisibilityScope? = null,
) {
    val vm: EditorViewModel = viewModel(factory = EditorViewModel.factory(container, noteId))
    val state by vm.state.collectAsState()
    val settings by container.settings.settings.collectAsState(initial = AppSettings())
    val notebooks by container.repo.notebooks().collectAsState(initial = emptyList())
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var menu by remember { mutableStateOf(false) }
    var showSearch by remember { mutableStateOf(startQuery.isNotBlank()) }
    var showPaper by remember { mutableStateOf(false) }
    var showReminder by remember { mutableStateOf(false) }
    var showSign by remember { mutableStateOf(false) }
    var recording by remember { mutableStateOf(false) }
    var recorder by remember { mutableStateOf<MediaRecorder?>(null) }
    var recordFile by remember { mutableStateOf<File?>(null) }
    var cropBytes by remember { mutableStateOf<ByteArray?>(null) }
    var cameraUri by remember { mutableStateOf<Uri?>(null) }
    var leaving by remember { mutableStateOf(false) }
    var consumedMode by remember { mutableStateOf(false) }
    var reminderReady by remember { mutableStateOf(false) }
    var reminderInitial by remember { mutableStateOf<ReminderEntity?>(null) }
    var reminderLabel by remember { mutableStateOf<String?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }
    var markdownPreview by remember { mutableStateOf<String?>(null) }
    var tagDialog by remember { mutableStateOf(false) }
    var tagDraft by remember { mutableStateOf("") }
    var noteTags by remember { mutableStateOf(emptyList<app.superbook.notes.data.db.TagEntity>()) }
    var readingMode by remember { mutableStateOf(false) }
    var pdfPreview by remember { mutableStateOf<String?>(null) }
    var printPreview by remember { mutableStateOf(false) }
    var attachmentPreview by remember { mutableStateOf<String?>(null) }
    var speechDraft by remember { mutableStateOf<String?>(null) }
    var linkDialog by remember { mutableStateOf(false) }
    var linkLabel by remember { mutableStateOf("") }
    var linkUrl by remember { mutableStateOf("https://") }
    var pendingLink by remember { mutableStateOf<MarkdownLink?>(null) }
    var showHistory by remember { mutableStateOf(false) }
    var historyItems by remember { mutableStateOf(emptyList<app.superbook.notes.data.db.NoteHistoryEntity>()) }
    var historyPreview by remember { mutableStateOf<String?>(null) }
    var historyPreviewId by remember { mutableStateOf<String?>(null) }
    var confirmClearHistory by remember { mutableStateOf(false) }
    var historyStatus by remember { mutableStateOf<String?>(null) }
    val speechAvailable = remember { OnDeviceSpeech.available(context) }

    fun leave() {
        if (leaving) return
        leaving = true
        val rec = recorder
        recorder = null
        val audio = if (rec != null) {
            runCatching { rec.stop() }
            runCatching { rec.release() }
            recording = false
            recordFile?.takeIf { it.exists() && it.length() > 0 && it.length() <= Limits.LARGE_VIDEO_BYTES }?.readBytes()
        } else {
            null
        }
        recordFile = null
        scope.launch {
            if (audio != null) vm.addAttachmentNow(AttachmentKind.AUDIO, "m4a", "audio/mp4", audio)
            vm.discardIfEmpty()
            onBack()
        }
    }

    fun loadImage(uri: Uri) {
        val length = container.files.lengthOf(uri)
        if (length > Limits.MAX_IMAGE_BYTES) {
            vm.showMessage("图片过大，请选择小于 ${Limits.MAX_IMAGE_BYTES / (1024 * 1024)} MB 的图片")
            return
        }
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    container.files.readUriCapped(uri, Limits.MAX_IMAGE_BYTES)
                }
            }.onSuccess { cropBytes = it }
                .onFailure { vm.showMessage(it.message ?: "无法读取图片") }
        }
    }

    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) loadImage(uri)
    }
    val backgroundPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            val length = container.files.lengthOf(uri)
            if (length > Limits.MAX_IMAGE_BYTES) {
                vm.showMessage("图片过大，请选择小于 ${Limits.MAX_IMAGE_BYTES / (1024 * 1024)} MB 的图片")
            } else {
                scope.launch {
                    runCatching {
                        withContext(Dispatchers.IO) {
                            container.files.readUriCapped(uri, Limits.MAX_IMAGE_BYTES)
                        }
                    }.onSuccess { vm.setBackgroundPhoto(it) }
                        .onFailure { vm.showMessage(it.message ?: "无法读取图片") }
                }
            }
        }
    }
    val videoPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) vm.addAttachmentUri(AttachmentKind.VIDEO, "mp4", "video/mp4", uri)
    }
    val takePicture = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val uri = cameraUri
        if (ok && uri != null) loadImage(uri)
    }
    val ocrPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    withContext(Dispatchers.IO) {
                        decodeBitmap(container.files.readUriCapped(uri, Limits.MAX_IMAGE_BYTES))
                    }
                }.onSuccess { bitmap ->
                    if (bitmap != null) vm.scanBitmap(bitmap) else vm.showMessage("无法识别这张图片")
                }.onFailure { vm.showMessage(it.message ?: "无法读取图片") }
            }
        }
    }
    val cameraPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            val file = File(context.cacheDir, "capture.jpg").apply { parentFile?.mkdirs(); createNewFile() }
            val uri = FileProvider.getUriForFile(context, context.packageName + ".files", file)
            cameraUri = uri
            takePicture.launch(uri)
        } else {
            vm.showMessage("需要相机权限才能拍照")
        }
    }
    val audioPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) recording = true else vm.showMessage("需要麦克风权限才能录音")
    }
    val pdfSaver = rememberLauncherForActivityResult(CreateDocument("application/pdf")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                val tmp = File(container.files.exportDir, "note-$noteId.pdf")
                PdfExporter.writeNotes(container, listOf(noteId), tmp)
                context.contentResolver.openOutputStream(uri)?.use { out -> tmp.inputStream().use { it.copyTo(out) } }
                    ?: error("无法写入所选位置")
            }.onSuccess { vm.showMessage("已导出 PDF。这不是加密备份。") }
                .onFailure { vm.showMessage(it.message ?: "导出失败") }
        }
    }
    val attachmentFolder = rememberLauncherForActivityResult(OpenDocumentTree()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        runCatching { context.contentResolver.takePersistableUriPermission(uri, flags) }
        scope.launch {
            runCatching {
                AttachmentExporter.writeNoteToTree(context, container, noteId, uri)
            }.onSuccess { vm.showMessage(it.message) }
                .onFailure { vm.showMessage(it.message ?: "导出失败") }
        }
    }
    val markdownSaver = rememberLauncherForActivityResult(CreateDocument("text/markdown")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                val tmp = File(container.files.exportDir, "note-$noteId.md")
                MarkdownExporter.writeNote(container, noteId, tmp)
                context.contentResolver.openOutputStream(uri)?.use { out -> tmp.inputStream().use { it.copyTo(out) } }
                    ?: error("无法写入所选位置")
            }.onSuccess { vm.showMessage("已导出 Markdown。这不是加密备份。") }
                .onFailure { vm.showMessage(it.message ?: "导出失败") }
        }
    }
    val speechLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val spoken = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
        if (!spoken.isNullOrBlank()) speechDraft = spoken
    }
    val speechPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) speechLauncher.launch(OnDeviceSpeech.intent()) else vm.showMessage("需要麦克风权限才能语音转文字")
    }
    LaunchedEffect(noteId, state.note?.updatedAt) {
        noteTags = container.repo.tagsForNote(noteId)
    }

    LaunchedEffect(startQuery, state.note?.uuid, state.locked, state.missing) {
        if (startQuery.isBlank() || state.note == null || state.locked || state.missing) return@LaunchedEffect
        showSearch = true
        vm.setQuery(startQuery)
    }

    LaunchedEffect(startMode, state.note?.uuid, state.locked, state.missing) {
        if (consumedMode || state.locked || state.missing) return@LaunchedEffect
        if (state.note == null || startMode.isBlank()) return@LaunchedEffect
        consumedMode = true
        when (startMode) {
            "photo" -> cameraPermission.launch(Manifest.permission.CAMERA)
            "voice" -> audioPermission.launch(Manifest.permission.RECORD_AUDIO)
            "todo" -> if (state.document.blocks.none { it is NoteBlock.Todo }) vm.addTodo()
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                val rec = recorder
                recorder = null
                val audio = if (rec != null) {
                    runCatching { rec.stop() }
                    runCatching { rec.release() }
                    recording = false
                    recordFile?.takeIf { it.exists() && it.length() > 0 && it.length() <= Limits.LARGE_VIDEO_BYTES }?.readBytes()
                } else {
                    null
                }
                recordFile = null
                vm.persistLeavingBlocking(audio)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            val rec = recorder
            recorder = null
            val audio = if (rec != null) {
                runCatching { rec.stop() }
                runCatching { rec.release() }
                recordFile?.takeIf { it.exists() && it.length() > 0 && it.length() <= Limits.LARGE_VIDEO_BYTES }?.readBytes()
            } else {
                null
            }
            vm.persistLeaving(audio)
        }
    }

    BackHandler(enabled = !leaving) { leave() }

    val sessionRev by container.session.revision.collectAsState()
    val view = LocalView.current
    val appLocked = sessionRev >= 0 && settings.lockEnabled && !container.session.appUnlocked
    val keepAwake = KeepScreenOn.shouldKeepAwake(
        enabled = settings.keepScreenOnWhileWriting,
        editorOpen = true,
        noteReady = state.note != null,
        noteLocked = state.locked,
        noteMissing = state.missing,
        appLocked = appLocked,
    )
    DisposableEffect(keepAwake, view) {
        val window = view.context.findActivity()?.window
        if (keepAwake) {
            window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val shared = if (sharedTransitionScope != null && animatedVisibilityScope != null) {
        with(sharedTransitionScope) {
            Modifier.sharedElement(
                rememberSharedContentState(key = "note-$noteId"),
                animatedVisibilityScope,
            )
        }
    } else {
        Modifier
    }
    Box(Modifier.fillMaxSize().then(shared)) {
    if (state.missing || state.locked) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text(if (state.missing) "无法打开" else "笔记已锁定") },
                    navigationIcon = { TextButton(onClick = { leave() }) { Text("返回") } },
                )
            },
        ) { padding ->
            Column(Modifier.fillMaxSize().padding(padding).padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(state.message ?: "无法打开这条笔记")
            }
        }
    } else NoteBackground(
        container = container,
        paperId = state.paperId,
        backgroundPath = state.backgroundPath,
        notebookUuid = state.notebookUuid,
        stamp = state.note?.updatedAt ?: 0L,
        dark = dark,
        modifier = Modifier.fillMaxSize(),
    ) {
    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        state.document.titleFromFirstLine(),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                navigationIcon = {
                    app.superbook.notes.ui.components.FrostedCircleButton(
                        onClick = { leave() },
                        contentDescription = "返回",
                        size = 40.dp,
                    ) {
                        app.superbook.notes.ui.icons.IconBack(tint = MaterialTheme.colorScheme.onBackground)
                    }
                },
                colors = androidx.compose.material3.TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Transparent,
                ),
                actions = {
                    if (!readingMode) {
                        IconButton(onClick = { vm.undo() }, enabled = state.canUndo) { Icon(Icons.AutoMirrored.Outlined.Undo, contentDescription = "撤销") }
                        IconButton(onClick = { vm.redo() }, enabled = state.canRedo) { Icon(Icons.AutoMirrored.Outlined.Redo, contentDescription = "重做") }
                    } else {
                        TextButton(onClick = { readingMode = false }) { Text(ReadingMode.EXIT) }
                    }
                    IconButton(onClick = { menu = true }) { Icon(Icons.Outlined.MoreVert, contentDescription = "更多") }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(
                            text = { Text(if (readingMode) ReadingMode.EXIT else ReadingMode.MENU) },
                            onClick = {
                                menu = false
                                scope.launch {
                                    vm.flush()
                                    val locked = state.locked || state.missing ||
                                        runCatching { container.repo.requireOpenNote(noteId) }.isFailure
                                    val refuse = ReadingMode.refuseIfLocked(locked, state.missing)
                                    if (refuse != null && !readingMode) {
                                        vm.showMessage(refuse)
                                    } else {
                                        readingMode = !readingMode
                                    }
                                }
                            },
                        )
                        if (!readingMode) {
                        DropdownMenuItem(text = { Text(if (state.note?.pinnedAt != null) "取消置顶" else "置顶") }, onClick = { vm.pin(state.note?.pinnedAt == null); menu = false })
                        DropdownMenuItem(text = { Text(if (state.note?.favoritedAt != null) "取消收藏" else "收藏") }, onClick = { vm.favorite(state.note?.favoritedAt == null); menu = false })
                        DropdownMenuItem(
                            text = { Text(if (state.note?.archivedAt != null) "取消归档" else "归档") },
                            onClick = {
                                menu = false
                                scope.launch {
                                    val wasArchived = state.note?.archivedAt != null
                                    val result = runCatching {
                                        if (wasArchived) vm.unarchiveAndReload() else vm.archiveAndWait()
                                    }
                                    result.onFailure { vm.showMessage(it.message ?: "无法更新归档") }
                                    if (result.isSuccess && !wasArchived) leave()
                                }
                            },
                        )
                        DropdownMenuItem(text = { Text("复制笔记") }, onClick = {
                            menu = false
                            scope.launch {
                                vm.flush()
                                runCatching { container.repo.duplicateNote(noteId) }
                                    .onSuccess { copy -> onOpenCopy(copy.uuid) }
                                    .onFailure { vm.showMessage(it.message ?: "无法复制笔记") }
                            }
                        })
                        DropdownMenuItem(text = { Text(NotePlainCopy.MENU) }, onClick = {
                            menu = false
                            scope.launch {
                                vm.flush()
                                val locked = runCatching { container.repo.requireOpenNote(noteId) }.isFailure
                                if (locked) {
                                    vm.showMessage(NotePlainCopy.LOCKED)
                                } else {
                                    runCatching { container.repo.plainTextForCopy(noteId) }
                                        .onSuccess { text ->
                                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                            clipboard.setPrimaryClip(ClipData.newPlainText("Superbook", text))
                                            vm.showMessage(NotePlainCopy.DONE)
                                        }
                                        .onFailure { vm.showMessage(it.message ?: NotePlainCopy.FAILED) }
                                }
                            }
                        })
                        DropdownMenuItem(text = { Text("标签") }, onClick = { tagDialog = true; menu = false })
                        DropdownMenuItem(text = { Text("导出 PDF") }, onClick = {
                            menu = false
                            scope.launch {
                                vm.flush()
                                pdfPreview = PdfExporter.previewText(container, listOf(noteId))
                            }
                        })
                        DropdownMenuItem(text = { Text(NotePrintPlan.MENU) }, onClick = {
                            menu = false
                            scope.launch {
                                vm.flush()
                                val locked = runCatching { container.repo.requireOpenNote(noteId) }.isFailure
                                if (locked) {
                                    vm.showMessage(NotePrintPlan.LOCKED)
                                } else {
                                    printPreview = true
                                }
                            }
                        })
                        DropdownMenuItem(text = { Text("导出 Markdown") }, onClick = {
                            menu = false
                            scope.launch {
                                vm.flush()
                                markdownPreview = MarkdownExporter.previewNote(container, noteId)
                            }
                        })
                        DropdownMenuItem(text = { Text("导出附件") }, onClick = {
                            menu = false
                            scope.launch {
                                vm.flush()
                                runCatching { AttachmentExporter.previewNote(container, noteId) }
                                    .onSuccess { attachmentPreview = it }
                                    .onFailure { vm.showMessage(it.message ?: "无法导出附件") }
                            }
                        })
                        DropdownMenuItem(text = { Text("搜索正文") }, onClick = { showSearch = true; menu = false })
                        DropdownMenuItem(text = { Text(NoteHistory.MENU) }, onClick = {
                            menu = false
                            scope.launch {
                                vm.flush()
                                val locked = runCatching { container.repo.requireOpenNote(noteId) }.isFailure
                                if (locked) {
                                    vm.showMessage(NoteHistory.LOCKED)
                                } else {
                                    historyItems = runCatching { container.repo.listHistory(noteId) }.getOrDefault(emptyList())
                                    historyPreview = null
                                    historyPreviewId = null
                                    historyStatus = null
                                    confirmClearHistory = false
                                    showHistory = true
                                }
                            }
                        })
                        DropdownMenuItem(text = { Text("纸张") }, onClick = { showPaper = true; menu = false })
                        DropdownMenuItem(text = { Text("提醒") }, onClick = { showReminder = true; menu = false })
                        DropdownMenuItem(text = { Text("分享长图") }, onClick = {
                            scope.launch {
                                vm.flush()
                                ShareNote.share(context, container, noteId)
                            }
                            menu = false
                        })
                        DropdownMenuItem(text = { Text("删除") }, onClick = {
                            menu = false
                            confirmDelete = true
                        })
                        }
                    }
                },
            )
        },
        bottomBar = {
            if (!readingMode) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.72f))
                    .horizontalScroll(rememberScrollState())
                    .padding(8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                FilterChip(selected = false, onClick = { vm.addParagraph() }, label = { Text("段落") })
                FilterChip(selected = false, onClick = { vm.addTodo() }, label = { Text("待办") }, leadingIcon = { Icon(Icons.Outlined.CheckBox, null) })
                FilterChip(selected = false, onClick = { vm.addBullet() }, label = { Text("列表") })
                FilterChip(selected = false, onClick = { vm.addQuote() }, label = { Text("引用") })
                FilterChip(selected = false, onClick = { vm.addCode() }, label = { Text("代码") })
                FilterChip(selected = false, onClick = { vm.addTable() }, label = { Text("表格") })
                FilterChip(selected = false, onClick = { vm.addDivider() }, label = { Text("分割线") })
                FilterChip(selected = false, onClick = { vm.toggleHeading() }, label = { Text("标题") })
                FilterChip(selected = false, onClick = { vm.toggleBold() }, label = { Text("粗体") })
                FilterChip(selected = false, onClick = { vm.toggleItalic() }, label = { Text("斜体") })
                FilterChip(selected = false, onClick = { vm.toggleUnderline() }, label = { Text("下划线") })
                FilterChip(selected = false, onClick = { vm.toggleStrikethrough() }, label = { Text("删除线") })
                FilterChip(selected = false, onClick = { linkDialog = true }, label = { Text("链接") })
                FilterChip(selected = false, onClick = { vm.indentFirstLine() }, label = { Text("首行缩进") })
                if (speechAvailable) {
                    FilterChip(selected = false, onClick = { speechPermission.launch(Manifest.permission.RECORD_AUDIO) }, label = { Text("语音转文字") })
                }
                FilterChip(selected = false, onClick = { imagePicker.launch("image/*") }, label = { Text("图片") })
                FilterChip(selected = false, onClick = { cameraPermission.launch(Manifest.permission.CAMERA) }, label = { Text("拍照") })
                FilterChip(selected = false, onClick = { videoPicker.launch("video/*") }, label = { Text("视频") })
                FilterChip(selected = recording, onClick = {
                    if (!recording) audioPermission.launch(Manifest.permission.RECORD_AUDIO) else stopRecording(vm, recorder, recordFile) { rec, file ->
                        recorder = rec
                        recordFile = file
                        recording = false
                    }
                }, label = { Text(if (recording) "停止录音" else "录音") })
                FilterChip(selected = false, onClick = { showSign = true }, label = { Text("签名") })
                FilterChip(selected = false, onClick = { ocrPicker.launch("image/*") }, label = { Text("扫描文字") })
            }
            }
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            Row(Modifier.padding(horizontal = 16.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (readingMode) ReadingMode.STATUS else if (state.saving) "正在保存…" else if (state.savedAt != null) "已自动保存" else "编辑中",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (!state.locked && !state.missing) {
                    Text(
                        app.superbook.notes.domain.NoteWordCount.label(state.document),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 12.dp),
                    )
                }
                Spacer(Modifier.weight(1f))
                if (!readingMode) {
                var nbMenu by remember { mutableStateOf(false) }
                TextButton(onClick = { nbMenu = true }) {
                    Text(notebooks.firstOrNull { it.uuid == state.notebookUuid }?.name ?: "未分类")
                }
                DropdownMenu(nbMenu, { nbMenu = false }) {
                    DropdownMenuItem(text = { Text("未分类") }, onClick = { vm.setNotebook(null); nbMenu = false })
                    notebooks.forEach { nb ->
                        DropdownMenuItem(text = { Text(nb.name) }, onClick = { vm.setNotebook(nb.uuid); nbMenu = false })
                    }
                }
                } else {
                    Text(
                        notebooks.firstOrNull { it.uuid == state.notebookUuid }?.name ?: "未分类",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (readingMode) {
                Text(
                    ReadingMode.LOCAL_ONLY,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp),
                )
            }
            if (noteTags.isNotEmpty()) {
                FlowRow(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    noteTags.forEach { tag ->
                        TagChip(name = tag.name, colorId = tag.color)
                    }
                }
            }
            reminderLabel?.let { label ->
                Text(
                    "提醒 $label",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }
            if (showSearch && !readingMode) {
                SearchBarField(
                    value = state.query,
                    onValueChange = vm::setQuery,
                    placeholder = NoteFindReplace.FIND_PLACEHOLDER,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
                SearchBarField(
                    value = state.replaceWith,
                    onValueChange = vm::setReplaceWith,
                    placeholder = NoteFindReplace.REPLACE_PLACEHOLDER,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(onClick = { vm.previousMatch() }) { Text(NoteFindReplace.PREVIOUS) }
                    TextButton(onClick = { vm.nextMatch() }) { Text(NoteFindReplace.NEXT) }
                    TextButton(onClick = { vm.replaceCurrentMatch() }) { Text(NoteFindReplace.REPLACE) }
                    TextButton(onClick = { vm.replaceAllMatches() }) { Text(NoteFindReplace.REPLACE_ALL) }
                }
                val matchStatus = NoteFindReplace.statusMessage(
                    state.query,
                    NoteFindReplace.matches(state.document, state.query).size,
                    state.matchIndex,
                )
                if (matchStatus.isNotBlank()) {
                    Text(
                        matchStatus,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp),
                    )
                }
            }
            if (state.note?.archivedAt != null) {
                Text(
                    "这条笔记已归档，不会出现在时间线、笔记本列表、收藏、最近打开、日历或普通搜索里。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }
            if (state.message != null) {
                Text(state.message!!, color = MaterialTheme.colorScheme.secondary, modifier = Modifier.padding(horizontal = 16.dp))
            }
            val listState = rememberLazyListState()
            LaunchedEffect(state.query, state.matchIndex, state.document.blocks) {
                if (state.query.isBlank()) return@LaunchedEffect
                val blockId = vm.currentMatchBlockId()
                val index = if (blockId != null) {
                    state.document.blocks.indexOfFirst { it.id == blockId }
                } else {
                    state.document.blocks.indexOfFirst { it.plainText().contains(state.query, ignoreCase = true) }
                }
                if (index >= 0) listState.animateScrollToItem(index)
            }
            LazyColumn(Modifier.weight(1f).padding(horizontal = 12.dp), state = listState) {
                items(state.document.blocks, key = { it.id }) { block ->
                    val highlight = state.query.isNotBlank() && (
                        block.id == vm.currentMatchBlockId() ||
                            NoteFindReplace.matches(state.document.copy(blocks = listOf(block)), state.query).isNotEmpty()
                        )
                    val canDelete = state.document.blocks.size > 1 || block is NoteBlock.Attachment || block is NoteBlock.Divider
                    BlockEditor(
                        container = container,
                        noteId = noteId,
                        notebookUuid = state.notebookUuid,
                        block = block,
                        highlight = highlight,
                        indentDefault = settings.indentFirstLine,
                        editorTextSize = settings.editorTextSize,
                        editorLineSpacing = settings.editorLineSpacing,
                        canMoveUp = BlockOrder.canMoveUp(state.document.blocks, block.id),
                        canMoveDown = BlockOrder.canMoveDown(state.document.blocks, block.id),
                        onMoveUp = { if (!readingMode) vm.moveBlock(block.id, -1) },
                        onMoveDown = { if (!readingMode) vm.moveBlock(block.id, 1) },
                        onChange = { if (!readingMode) vm.updateBlock(block.id, it) },
                        onToggle = { if (!readingMode) vm.toggleTodo(block.id) },
                        onLinkClick = { pendingLink = it },
                        readOnly = readingMode,
                        onDelete = if (canDelete && !readingMode) {
                            { vm.removeBlock(block.id) }
                        } else {
                            null
                        },
                    )
                }
                item { Spacer(Modifier.height(80.dp)) }
            }
        }
    }
    }
    }

    LaunchedEffect(recording) {
        if (recording && recorder == null) {
            val file = File(context.cacheDir, "rec-${System.currentTimeMillis()}.m4a")
            val rec = if (Build.VERSION.SDK_INT >= 31) MediaRecorder(context) else MediaRecorder()
            try {
                rec.setAudioSource(MediaRecorder.AudioSource.MIC)
                rec.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                rec.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                rec.setOutputFile(file.absolutePath)
                rec.prepare()
                rec.start()
                recordFile = file
                recorder = rec
            } catch (_: Exception) {
                runCatching { rec.release() }
                file.delete()
                recording = false
                vm.showMessage("无法开始录音")
            }
        }
    }

    LaunchedEffect(showReminder) {
        if (!showReminder) {
            reminderReady = false
            return@LaunchedEffect
        }
        reminderInitial = container.repo.reminderFor(noteId)
        reminderReady = true
    }

    LaunchedEffect(noteId, state.message, showReminder) {
        val reminder = container.repo.reminderFor(noteId)
        reminderLabel = if (reminder?.enabled == true) {
            SimpleDateFormat("M月d日 HH:mm", Locale.CHINA).format(Date(reminder.eventAt))
        } else {
            null
        }
    }

    if (showHistory) {
        AlertDialog(
            onDismissRequest = { showHistory = false },
            title = { Text(NoteHistory.MENU) },
            text = {
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(NoteHistory.PRIVACY, style = MaterialTheme.typography.bodySmall)
                    if (historyItems.isEmpty()) {
                        Text(NoteHistory.EMPTY)
                        Text(NoteHistory.EMPTY_HINT, style = MaterialTheme.typography.bodySmall)
                    } else {
                        historyItems.forEach { item ->
                            val stamp = java.text.SimpleDateFormat("M月d日 HH:mm", java.util.Locale.CHINA)
                                .format(java.util.Date(item.savedAt))
                            Column(Modifier.fillMaxWidth()) {
                                Text(stamp)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    TextButton(onClick = {
                                        scope.launch {
                                            historyPreviewId = item.uuid
                                            historyPreview = runCatching {
                                                NotePlainCopy.fromDocument(container.repo.previewHistory(noteId, item.uuid))
                                            }.getOrElse { it.message ?: NoteHistory.LOCKED }
                                        }
                                    }) { Text(NoteHistory.PREVIEW) }
                                    TextButton(onClick = {
                                        scope.launch {
                                            vm.restoreHistoryVersion(item.uuid)
                                            showHistory = false
                                        }
                                    }) { Text(NoteHistory.RESTORE) }
                                }
                            }
                        }
                    }
                    TextButton(onClick = {
                        scope.launch {
                            val locked = runCatching { container.repo.requireOpenNote(noteId) }.isFailure
                            if (locked) {
                                vm.showMessage(NoteHistory.LOCKED)
                                showHistory = false
                                return@launch
                            }
                            val items = runCatching { container.repo.listHistory(noteId) }.getOrElse {
                                vm.showMessage(it.message ?: NoteHistory.LOCKED)
                                showHistory = false
                                return@launch
                            }
                            historyItems = items
                            val empty = NoteHistory.clearEmptyOrNull(items.size)
                            if (empty != null) {
                                historyStatus = empty
                            } else {
                                confirmClearHistory = true
                            }
                        }
                    }) { Text(NoteHistory.CLEAR) }
                    historyStatus?.let { message ->
                        Text(message, style = MaterialTheme.typography.bodySmall)
                    }
                    historyPreview?.let { preview ->
                        Text(preview, style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showHistory = false }) { Text("关闭") } },
        )
    }
    if (confirmClearHistory) {
        AlertDialog(
            onDismissRequest = { confirmClearHistory = false },
            title = { Text(NoteHistory.CLEAR) },
            text = { Text(NoteHistory.CLEAR_BODY) },
            confirmButton = {
                TextButton(onClick = {
                    confirmClearHistory = false
                    scope.launch {
                        runCatching { vm.clearHistoryVersions() }
                            .onSuccess { cleared ->
                                historyItems = emptyList()
                                historyPreview = null
                                historyPreviewId = null
                                historyStatus = if (cleared <= 0) NoteHistory.CLEAR_EMPTY else NoteHistory.CLEARED
                            }
                            .onFailure {
                                historyStatus = it.message ?: NoteHistory.LOCKED
                                showHistory = false
                            }
                    }
                }) { Text(NoteHistory.CLEAR_CONFIRM) }
            },
            dismissButton = { TextButton(onClick = { confirmClearHistory = false }) { Text("取消") } },
        )
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("删除笔记") },
            text = { Text("笔记会移到回收站，提醒会先停掉。") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    if (leaving) return@TextButton
                    leaving = true
                    scope.launch {
                        vm.deleteAndWait()
                        onBack()
                    }
                }) { Text("删除") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("取消") } },
        )
    }
    if (tagDialog) {
        AlertDialog(
            onDismissRequest = { tagDialog = false },
            title = { Text("标签") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (noteTags.isEmpty()) {
                        Text("还没有标签")
                    } else {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            noteTags.forEach { tag -> TagChip(name = tag.name, colorId = tag.color) }
                        }
                    }
                    OutlinedTextField(value = tagDraft, onValueChange = { tagDraft = it }, label = { Text("新标签") })
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        if (tagDraft.isNotBlank()) {
                            runCatching { container.repo.addTagToNote(noteId, tagDraft) }
                                .onFailure { vm.showMessage(it.message ?: "无法添加标签") }
                            tagDraft = ""
                            noteTags = container.repo.tagsForNote(noteId)
                        }
                    }
                }) { Text("添加") }
            },
            dismissButton = { TextButton(onClick = { tagDialog = false }) { Text("关闭") } },
        )
    }
    if (pdfPreview != null) {
        AlertDialog(
            onDismissRequest = { pdfPreview = null },
            title = { Text("导出 PDF") },
            text = { Text(pdfPreview!!) },
            confirmButton = {
                TextButton(onClick = {
                    pdfPreview = null
                    pdfSaver.launch("superbook-note.pdf")
                }) { Text("选择保存位置") }
            },
            dismissButton = { TextButton(onClick = { pdfPreview = null }) { Text("取消") } },
        )
    }
    if (printPreview) {
        AlertDialog(
            onDismissRequest = { printPreview = false },
            title = { Text(NotePrintPlan.MENU) },
            text = { Text(NotePrintPlan.PRIVACY_NOTICE + "\n\n" + NotePrintPlan.CONFIRM_HINT) },
            confirmButton = {
                TextButton(onClick = {
                    printPreview = false
                    scope.launch {
                        runCatching {
                            vm.flush()
                            NotePrinter.printNote(context, container, noteId)
                        }.onFailure { vm.showMessage(it.message ?: NotePrintPlan.FAILED) }
                    }
                }) { Text("打开打印") }
            },
            dismissButton = { TextButton(onClick = { printPreview = false }) { Text("取消") } },
        )
    }
    if (attachmentPreview != null) {
        AlertDialog(
            onDismissRequest = { attachmentPreview = null },
            title = { Text("导出附件") },
            text = { Text(attachmentPreview!!) },
            confirmButton = {
                TextButton(onClick = {
                    attachmentPreview = null
                    attachmentFolder.launch(null)
                }) { Text("选择保存位置") }
            },
            dismissButton = { TextButton(onClick = { attachmentPreview = null }) { Text("取消") } },
        )
    }
    if (markdownPreview != null) {
        AlertDialog(
            onDismissRequest = { markdownPreview = null },
            title = { Text("导出 Markdown") },
            text = { Text(markdownPreview!! + "\n\n" + MarkdownCodec.PRIVACY_NOTICE) },
            confirmButton = {
                TextButton(onClick = {
                    markdownPreview = null
                    markdownSaver.launch("superbook-note.md")
                }) { Text("选择保存位置") }
            },
            dismissButton = { TextButton(onClick = { markdownPreview = null }) { Text("取消") } },
        )
    }
    if (linkDialog) {
        AlertDialog(
            onDismissRequest = { linkDialog = false },
            title = { Text("插入链接") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("链接会保存在正文里。点按后会先显示地址，确认后才打开。")
                    OutlinedTextField(value = linkLabel, onValueChange = { linkLabel = it }, label = { Text("链接文字") })
                    OutlinedTextField(value = linkUrl, onValueChange = { linkUrl = it }, label = { Text("链接地址") })
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    vm.insertLink(linkLabel, linkUrl)
                    linkDialog = false
                    linkLabel = ""
                    linkUrl = "https://"
                }) { Text("插入") }
            },
            dismissButton = { TextButton(onClick = { linkDialog = false }) { Text("取消") } },
        )
    }
    pendingLink?.let { link ->
        AlertDialog(
            onDismissRequest = { pendingLink = null },
            title = { Text(MarkdownLinks.confirmationTitle()) },
            text = { Text(MarkdownLinks.confirmationBody(link.url)) },
            confirmButton = {
                TextButton(onClick = {
                    val url = link.url
                    pendingLink = null
                    if (!MarkdownLinks.shouldOpen(confirmed = true, url = url)) {
                        vm.showMessage(MarkdownLinks.unsafeMessage())
                    } else {
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                        }.onFailure { vm.showMessage("无法打开这个链接") }
                    }
                }) { Text(MarkdownLinks.confirmAction()) }
            },
            dismissButton = {
                TextButton(onClick = { pendingLink = null }) { Text(MarkdownLinks.cancelAction()) }
            },
        )
    }
    if (speechDraft != null) {
        var edited by remember(speechDraft) { mutableStateOf(speechDraft.orEmpty()) }
        AlertDialog(
            onDismissRequest = { speechDraft = null },
            title = { Text("确认识别结果") },
            text = {
                Column {
                    Text("识别在本机完成，不会上传录音。可以先改文字再插入。")
                    OutlinedTextField(value = edited, onValueChange = { edited = it }, label = { Text("识别文字") })
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    vm.insertRecognizedText(edited)
                    speechDraft = null
                }) { Text("插入笔记") }
            },
            dismissButton = { TextButton(onClick = { speechDraft = null }) { Text("取消") } },
        )
    }
    if (showPaper) {
        AlertDialog(
            onDismissRequest = { showPaper = false },
            title = { Text("纸张与背景") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    PaperSwatchRow(
                        selectedId = state.paperId,
                        dark = dark,
                        onSelect = { vm.setPaper(it) },
                    )
                    Text(
                        "纸张颜色会作为底色。相册背景图会叠在纸张上，更换纸张不会去掉背景图。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    TextButton(onClick = {
                        showPaper = false
                        backgroundPicker.launch("image/*")
                    }) { Text("从相册选择背景图") }
                    if (state.backgroundPath != null) {
                        TextButton(onClick = {
                            vm.clearBackgroundPhoto()
                        }) { Text("去掉背景图") }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showPaper = false }) { Text("关闭") } },
        )
    }
    if (showReminder && reminderReady) {
        ReminderPickerDialog(
            initialEventAt = reminderInitial?.eventAt,
            initialLead = reminderInitial?.leadTimeMinutes ?: 0,
            initialRepeat = reminderInitial?.repeatRule ?: RepeatRules.NONE,
            onDismiss = { showReminder = false },
            onSave = { at, lead, repeat ->
                vm.saveReminder(at, lead, repeat)
                showReminder = false
            },
            onClear = if (reminderInitial != null) {
                {
                    vm.clearReminder()
                    showReminder = false
                }
            } else {
                null
            },
        )
    }
    if (showSign) {
        SignatureDialog(
            onDismiss = { showSign = false },
            onSave = { bmp ->
                if (settings.useCustomSignature) {
                    val file = File(container.files.signatures, "custom.png")
                    file.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
                    scope.launch { container.settings.setSignaturePath(file.absolutePath) }
                }
                vm.insertSignature(bmp)
                showSign = false
            },
        )
    }
    if (cropBytes != null) {
        FreeFormCropDialog(
            bytes = cropBytes!!,
            onDismiss = { cropBytes = null },
            onCropped = { cropped ->
                val out = java.io.ByteArrayOutputStream()
                cropped.compress(Bitmap.CompressFormat.JPEG, 90, out)
                vm.addAttachment(AttachmentKind.IMAGE, "jpg", "image/jpeg", out.toByteArray())
                cropBytes = null
            },
            onUseOriginal = {
                vm.addAttachment(AttachmentKind.IMAGE, "jpg", "image/jpeg", cropBytes!!)
                cropBytes = null
            },
        )
    }
}

@Composable
private fun BlockEditor(
    container: AppContainer,
    noteId: String,
    notebookUuid: String?,
    block: NoteBlock,
    highlight: Boolean,
    indentDefault: Boolean,
    editorTextSize: String,
    editorLineSpacing: String,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onChange: ((NoteBlock) -> NoteBlock) -> Unit,
    onToggle: () -> Unit,
    onLinkClick: (MarkdownLink) -> Unit,
    onDelete: (() -> Unit)?,
    readOnly: Boolean = false,
) {
    val bg = if (highlight) MaterialTheme.colorScheme.secondary.copy(alpha = 0.15f) else Color.Transparent
    val bodySp = EditorTextSize.bodySp(editorTextSize).sp
    val headingSp = EditorTextSize.headingSp(editorTextSize).sp
    val compactSp = EditorTextSize.compactSp(editorTextSize).sp
    val bodyLineHeight = EditorLineSpacing.lineHeightSp(EditorTextSize.bodySp(editorTextSize), editorLineSpacing)?.sp
        ?: androidx.compose.ui.unit.TextUnit.Unspecified
    val headingLineHeight = EditorLineSpacing.lineHeightSp(EditorTextSize.headingSp(editorTextSize), editorLineSpacing)?.sp
        ?: androidx.compose.ui.unit.TextUnit.Unspecified
    val compactLineHeight = EditorLineSpacing.lineHeightSp(EditorTextSize.compactSp(editorTextSize), editorLineSpacing)?.sp
        ?: androidx.compose.ui.unit.TextUnit.Unspecified
    val fieldColors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
        focusedContainerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
        unfocusedContainerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.62f),
    )
    Column(Modifier.fillMaxWidth()) {
    when (block) {
        is NoteBlock.Paragraph -> OutlinedTextField(
            value = block.text,
            onValueChange = { text -> if (!readOnly) onChange { block -> (block as? NoteBlock.Paragraph)?.copy(text = text) ?: block } },
            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp).background(bg),
            readOnly = readOnly,
            colors = fieldColors,
            textStyle = TextStyle(
                fontSize = if (block.heading) headingSp else bodySp,
                lineHeight = if (block.heading) headingLineHeight else bodyLineHeight,
                fontWeight = if (block.heading || block.bold) androidx.compose.ui.text.font.FontWeight.Bold else androidx.compose.ui.text.font.FontWeight.Normal,
                fontStyle = if (block.italic) androidx.compose.ui.text.font.FontStyle.Italic else androidx.compose.ui.text.font.FontStyle.Normal,
                textDecoration = blockDecorations(block.underline, block.strikethrough),
                textIndent = if (block.firstLineIndent || indentDefault) TextIndent(firstLine = 28.sp) else TextIndent.None,
            ),
            placeholder = { Text(if (block.heading) "标题" else "写点什么…") },
        )
        is NoteBlock.Todo -> Row(Modifier.fillMaxWidth().background(bg), verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = block.checked, onCheckedChange = { if (!readOnly) onToggle() }, enabled = !readOnly)
            OutlinedTextField(
                value = block.text,
                onValueChange = { text -> if (!readOnly) onChange { block -> (block as? NoteBlock.Todo)?.copy(text = text) ?: block } },
                modifier = Modifier.weight(1f),
                readOnly = readOnly,
                colors = fieldColors,
                textStyle = TextStyle(
                    fontSize = bodySp,
                    lineHeight = bodyLineHeight,
                    textDecoration = blockDecorations(block.underline, block.strikethrough || block.checked),
                    fontWeight = if (block.bold) androidx.compose.ui.text.font.FontWeight.Bold else androidx.compose.ui.text.font.FontWeight.Normal,
                    fontStyle = if (block.italic) androidx.compose.ui.text.font.FontStyle.Italic else androidx.compose.ui.text.font.FontStyle.Normal,
                ),
                placeholder = { Text("待办事项") },
            )
        }
        is NoteBlock.Bullet -> Row(Modifier.fillMaxWidth().padding(start = if (block.indent) 20.dp else 0.dp).background(bg), verticalAlignment = Alignment.CenterVertically) {
            Text("•  ", style = MaterialTheme.typography.titleMedium)
            OutlinedTextField(
                value = block.text,
                onValueChange = { text -> if (!readOnly) onChange { block -> (block as? NoteBlock.Bullet)?.copy(text = text) ?: block } },
                modifier = Modifier.weight(1f),
                readOnly = readOnly,
                colors = fieldColors,
                textStyle = TextStyle(
                    fontSize = bodySp,
                    lineHeight = bodyLineHeight,
                    fontWeight = if (block.bold) androidx.compose.ui.text.font.FontWeight.Bold else androidx.compose.ui.text.font.FontWeight.Normal,
                    fontStyle = if (block.italic) androidx.compose.ui.text.font.FontStyle.Italic else androidx.compose.ui.text.font.FontStyle.Normal,
                    textDecoration = blockDecorations(block.underline, block.strikethrough),
                ),
            )
        }
        is NoteBlock.Quote -> Row(Modifier.fillMaxWidth().background(bg), verticalAlignment = Alignment.CenterVertically) {
            Text("▍ ", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            OutlinedTextField(
                value = block.text,
                onValueChange = { text -> if (!readOnly) onChange { block -> (block as? NoteBlock.Quote)?.copy(text = text) ?: block } },
                modifier = Modifier.weight(1f),
                readOnly = readOnly,
                colors = fieldColors,
                textStyle = TextStyle(
                    fontSize = bodySp,
                    lineHeight = bodyLineHeight,
                    fontStyle = androidx.compose.ui.text.font.FontStyle.Italic,
                    fontWeight = if (block.bold) androidx.compose.ui.text.font.FontWeight.Bold else androidx.compose.ui.text.font.FontWeight.Normal,
                    textDecoration = blockDecorations(block.underline, block.strikethrough),
                ),
                placeholder = { Text("引用") },
            )
        }
        is NoteBlock.Code -> OutlinedTextField(
            value = block.text,
            onValueChange = { text -> if (!readOnly) onChange { block -> (block as? NoteBlock.Code)?.copy(text = text) ?: block } },
            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp).background(bg),
            readOnly = readOnly,
            colors = fieldColors,
            textStyle = TextStyle(fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace, fontSize = compactSp, lineHeight = compactLineHeight),
            placeholder = { Text("代码") },
        )
        is NoteBlock.Attachment -> Box(Modifier.fillMaxWidth().background(bg)) {
            AttachmentPreview(container, noteId, notebookUuid, block)
        }
        is NoteBlock.Divider -> Box(
            Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp)
                .height(1.dp)
                .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)),
        )
        is NoteBlock.Table -> Column(Modifier.fillMaxWidth().background(bg).padding(vertical = 4.dp)) {
            if (!readOnly) {
            Text(
                MarkdownTable.EDIT_NOTICE,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 6.dp),
            )
            }
            block.rows.forEachIndexed { rowIndex, row ->
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    row.forEachIndexed { columnIndex, cell ->
                        OutlinedTextField(
                            value = cell,
                            onValueChange = { text ->
                                if (!readOnly) {
                                    onChange { current ->
                                        (current as? NoteBlock.Table)?.withCell(rowIndex, columnIndex, text) ?: current
                                    }
                                }
                            },
                            modifier = Modifier.width(140.dp),
                            readOnly = readOnly,
                            colors = fieldColors,
                            textStyle = TextStyle(
                                fontWeight = if (rowIndex == 0) androidx.compose.ui.text.font.FontWeight.Bold else androidx.compose.ui.text.font.FontWeight.Normal,
                                fontSize = compactSp,
                            ),
                            singleLine = true,
                        )
                    }
                    if (!readOnly && block.rows.size > 1) {
                        TextButton(onClick = {
                            onChange { current ->
                                (current as? NoteBlock.Table)?.removeRow(rowIndex) ?: current
                            }
                        }) { Text("删除此行") }
                    }
                }
            }
            if (!readOnly && (block.rows.firstOrNull()?.size ?: 0) > 1) {
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    block.rows.first().forEachIndexed { columnIndex, _ ->
                        TextButton(onClick = {
                            onChange { current ->
                                (current as? NoteBlock.Table)?.removeColumn(columnIndex) ?: current
                            }
                        }) { Text("删除第${columnIndex + 1}列") }
                    }
                }
            }
            if (!readOnly) {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                TextButton(onClick = {
                    onChange { current -> (current as? NoteBlock.Table)?.addRow() ?: current }
                }) { Text("添加一行") }
                TextButton(onClick = {
                    onChange { current -> (current as? NoteBlock.Table)?.addColumn() ?: current }
                }) { Text("添加一列") }
            }
            }
        }
    }
        MarkdownLinkButtons(text = block.plainText(), onLinkClick = onLinkClick)
        if (!readOnly) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = onMoveUp, enabled = canMoveUp) { Text(BlockOrder.UP) }
            TextButton(onClick = onMoveDown, enabled = canMoveDown) { Text(BlockOrder.DOWN) }
            if (onDelete != null) {
                TextButton(onClick = onDelete) { Text("删除这段") }
            }
        }
        }
    }
}

private fun Context.findActivity(): Activity? {
    var current: Context = this
    while (current is ContextWrapper) {
        if (current is Activity) return current
        current = current.baseContext
    }
    return null
}

private fun blockDecorations(underline: Boolean, strikethrough: Boolean): TextDecoration {
    val marks = buildList {
        if (underline) add(TextDecoration.Underline)
        if (strikethrough) add(TextDecoration.LineThrough)
    }
    return if (marks.isEmpty()) TextDecoration.None else TextDecoration.combine(marks)
}

@Composable
private fun MarkdownLinkButtons(
    text: String,
    onLinkClick: (MarkdownLink) -> Unit,
) {
    val links = MarkdownLinks.findAll(text)
    if (links.isEmpty()) return
    Column(Modifier.fillMaxWidth().padding(top = 2.dp)) {
        links.forEach { link ->
            TextButton(onClick = { onLinkClick(link) }) {
                Text("链接：${link.label}")
            }
        }
    }
}

@Composable
fun SignatureDialog(onDismiss: () -> Unit, onSave: (Bitmap) -> Unit) {
    val paths = remember { mutableStateListOf<List<Offset>>() }
    var current by remember { mutableStateOf(listOf<Offset>()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("手写签名") },
        text = {
            Canvas(
                Modifier.fillMaxWidth().height(180.dp).background(Color.White).pointerInput(Unit) {
                    detectDragGestures(
                        onDragStart = { current = listOf(it) },
                        onDrag = { change, _ -> current = current + change.position },
                        onDragEnd = { paths.add(current); current = emptyList() },
                    )
                }
            ) {
                (paths + listOf(current)).forEach { pts ->
                    if (pts.size > 1) {
                        val path = Path().apply {
                            moveTo(pts.first().x, pts.first().y)
                            pts.drop(1).forEach { lineTo(it.x, it.y) }
                        }
                        drawPath(path, Color.Black, style = Stroke(width = 6f))
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val bmp = Bitmap.createBitmap(720, 360, Bitmap.Config.ARGB_8888)
                val canvas = android.graphics.Canvas(bmp)
                canvas.drawColor(android.graphics.Color.WHITE)
                val paint = Paint().apply { color = android.graphics.Color.BLACK; strokeWidth = 8f; style = Paint.Style.STROKE; isAntiAlias = true }
                paths.forEach { pts ->
                    if (pts.size > 1) {
                        val path = android.graphics.Path()
                        path.moveTo(pts.first().x * 2, pts.first().y * 2)
                        pts.drop(1).forEach { path.lineTo(it.x * 2, it.y * 2) }
                        canvas.drawPath(path, paint)
                    }
                }
                onSave(bmp)
            }) { Text("插入") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

private fun stopRecording(
    vm: EditorViewModel,
    recorder: MediaRecorder?,
    recordFile: File?,
    update: (MediaRecorder?, File?) -> Unit,
) {
    update(null, null)
    runCatching { recorder?.stop() }
    runCatching { recorder?.release() }
    if (recordFile != null && recordFile.exists() && recordFile.length() > 0 && recordFile.length() <= Limits.LARGE_VIDEO_BYTES) {
        vm.addAttachment(AttachmentKind.AUDIO, "m4a", "audio/mp4", recordFile.readBytes())
    } else if (recordFile != null && recordFile.length() > Limits.LARGE_VIDEO_BYTES) {
        vm.showMessage("录音过长，没有保存")
    }
}

@Composable
private fun NoteBackground(
    container: AppContainer,
    paperId: String,
    backgroundPath: String?,
    notebookUuid: String?,
    stamp: Long,
    dark: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val paper = Papers.background(paperId, dark)
    val context = LocalContext.current
    var photo by remember(backgroundPath, notebookUuid, stamp) { mutableStateOf<java.io.File?>(null) }
    LaunchedEffect(backgroundPath, notebookUuid, stamp) {
        photo = if (backgroundPath.isNullOrBlank()) {
            null
        } else {
            runCatching {
                withContext(Dispatchers.IO) {
                    val key = notebookUuid?.let { container.session.notebookKey(it) }
                    container.files.readableNoteBackground(backgroundPath, key, "bg-${backgroundPath.hashCode()}-$stamp")
                }
            }.getOrNull()
        }
    }
    Box(modifier.background(paper)) {
        val image = photo
        if (image != null && image.exists()) {
            coil.compose.AsyncImage(
                model = ImageRequest.Builder(context)
                    .data(image)
                    .memoryCacheKey("${image.absolutePath}-$stamp")
                    .diskCacheKey("${image.absolutePath}-$stamp")
                    .build(),
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
            )
            Box(
                Modifier
                    .fillMaxSize()
                    .background(paper.copy(alpha = if (dark) 0.78f else 0.74f)),
            )
        }
        content()
    }
}

private fun Color.luminance(): Float = 0.2126f * red + 0.7152f * green + 0.0722f * blue
