package app.superbook.notes.ui.editor

import android.Manifest
import android.graphics.Bitmap
import android.graphics.Paint
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextIndent
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import app.superbook.notes.AppContainer
import app.superbook.notes.data.prefs.AppSettings
import app.superbook.notes.data.repo.RepeatRules
import app.superbook.notes.domain.model.AttachmentKind
import app.superbook.notes.domain.model.NoteBlock
import app.superbook.notes.ui.share.ShareNote
import app.superbook.notes.ui.theme.Papers
import kotlinx.coroutines.launch
import java.io.File
import java.util.Calendar

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditorScreen(
    container: AppContainer,
    noteId: String,
    startMode: String,
    onBack: () -> Unit,
) {
    val vm: EditorViewModel = viewModel(factory = EditorViewModel.factory(container, noteId))
    val state by vm.state.collectAsState()
    val settings by container.settings.settings.collectAsState(initial = AppSettings())
    val notebooks by container.repo.notebooks().collectAsState(initial = emptyList())
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var menu by remember { mutableStateOf(false) }
    var showSearch by remember { mutableStateOf(false) }
    var showPaper by remember { mutableStateOf(false) }
    var showReminder by remember { mutableStateOf(false) }
    var showSign by remember { mutableStateOf(false) }
    var recording by remember { mutableStateOf(false) }
    var recorder by remember { mutableStateOf<MediaRecorder?>(null) }
    var recordFile by remember { mutableStateOf<File?>(null) }
    var cropBytes by remember { mutableStateOf<ByteArray?>(null) }
    var cameraUri by remember { mutableStateOf<Uri?>(null) }

    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            context.contentResolver.openInputStream(uri)?.use { vm.addAttachment(AttachmentKind.IMAGE, "jpg", "image/jpeg", it.readBytes()) }
        }
    }
    val videoPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            context.contentResolver.openInputStream(uri)?.use { vm.addAttachment(AttachmentKind.VIDEO, "mp4", "video/mp4", it.readBytes()) }
        }
    }
    val takePicture = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val uri = cameraUri
        if (ok && uri != null) {
            context.contentResolver.openInputStream(uri)?.use { cropBytes = it.readBytes() }
        }
    }
    val ocrPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                decodeBitmap(stream.readBytes())?.let { vm.scanBitmap(it) }
            }
        }
    }
    val cameraPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            val file = File(context.cacheDir, "capture.jpg").apply { parentFile?.mkdirs(); createNewFile() }
            val uri = FileProvider.getUriForFile(context, context.packageName + ".files", file)
            cameraUri = uri
            takePicture.launch(uri)
        }
    }
    val audioPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) recording = true
    }

    LaunchedEffect(startMode, state.note) {
        if (state.note == null) return@LaunchedEffect
        when (startMode) {
            "photo" -> cameraPermission.launch(Manifest.permission.CAMERA)
            "voice" -> audioPermission.launch(Manifest.permission.RECORD_AUDIO)
            "todo" -> if (state.document.blocks.none { it is NoteBlock.Todo }) vm.addTodo()
        }
    }

    DisposableEffect(Unit) {
        onDispose { vm.persistNowBlocking() }
    }

    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(state.document.titleFromFirstLine()) },
                navigationIcon = { TextButton(onClick = { vm.persistNowBlocking(); onBack() }) { Text("返回") } },
                actions = {
                    IconButton(onClick = { vm.undo() }, enabled = state.canUndo) { Icon(Icons.AutoMirrored.Outlined.Undo, contentDescription = "撤销") }
                    IconButton(onClick = { vm.redo() }, enabled = state.canRedo) { Icon(Icons.AutoMirrored.Outlined.Redo, contentDescription = "重做") }
                    IconButton(onClick = { menu = true }) { Icon(Icons.Outlined.MoreVert, contentDescription = "更多") }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(text = { Text(if (state.note?.pinnedAt != null) "取消置顶" else "置顶") }, onClick = { vm.pin(state.note?.pinnedAt == null); menu = false })
                        DropdownMenuItem(text = { Text("搜索正文") }, onClick = { showSearch = true; menu = false })
                        DropdownMenuItem(text = { Text("纸张") }, onClick = { showPaper = true; menu = false })
                        DropdownMenuItem(text = { Text("提醒") }, onClick = { showReminder = true; menu = false })
                        DropdownMenuItem(text = { Text("分享长图") }, onClick = {
                            scope.launch {
                                vm.persistNowBlocking()
                                ShareNote.share(context, container, noteId)
                            }
                            menu = false
                        })
                        DropdownMenuItem(text = { Text("删除") }, onClick = { vm.delete(); menu = false; onBack() })
                    }
                },
            )
        },
        bottomBar = {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                FilterChip(selected = false, onClick = { vm.addTodo() }, label = { Text("待办") }, leadingIcon = { Icon(Icons.Outlined.CheckBox, null) })
                FilterChip(selected = false, onClick = { vm.addBullet() }, label = { Text("列表") })
                FilterChip(selected = false, onClick = { vm.indentFirstLine() }, label = { Text("首行缩进") })
                FilterChip(selected = false, onClick = { imagePicker.launch("image/*") }, label = { Text("图片") })
                FilterChip(selected = false, onClick = { cameraPermission.launch(Manifest.permission.CAMERA) }, label = { Text("拍照") })
                FilterChip(selected = false, onClick = { videoPicker.launch("video/*") }, label = { Text("视频") })
                FilterChip(selected = recording, onClick = {
                    if (!recording) audioPermission.launch(Manifest.permission.RECORD_AUDIO) else {
                        recorder?.apply { stop(); release() }
                        recorder = null
                        recording = false
                        recordFile?.readBytes()?.let { vm.addAttachment(AttachmentKind.AUDIO, "m4a", "audio/mp4", it) }
                    }
                }, label = { Text(if (recording) "停止录音" else "录音") })
                FilterChip(selected = false, onClick = { showSign = true }, label = { Text("签名") })
                FilterChip(selected = false, onClick = { ocrPicker.launch("image/*") }, label = { Text("扫描文字") })
            }
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).background(Papers.background(state.paperId, dark)),
        ) {
            Row(Modifier.padding(horizontal = 16.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (state.saving) "正在保存…" else if (state.savedAt != null) "已自动保存" else "编辑中",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.weight(1f))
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
            }
            if (showSearch) {
                OutlinedTextField(
                    value = state.query,
                    onValueChange = vm::setQuery,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    label = { Text("在正文中查找") },
                    singleLine = true,
                )
            }
            if (state.message != null) {
                Text(state.message!!, color = MaterialTheme.colorScheme.secondary, modifier = Modifier.padding(horizontal = 16.dp))
            }
            LazyColumn(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                items(state.document.blocks, key = { it.id }) { block ->
                    val highlight = state.query.isNotBlank() && block.plainText().contains(state.query, ignoreCase = true)
                    BlockEditor(
                        block = block,
                        highlight = highlight,
                        indentDefault = settings.indentFirstLine,
                        onChange = { vm.updateBlock(block.id, it) },
                        onToggle = { vm.toggleTodo(block.id) },
                    )
                }
                item { Spacer(Modifier.height(80.dp)) }
            }
        }
    }

    LaunchedEffect(recording) {
        if (recording && recorder == null) {
            val file = File(context.cacheDir, "rec-${System.currentTimeMillis()}.m4a")
            recordFile = file
            val rec = if (Build.VERSION.SDK_INT >= 31) MediaRecorder(context) else MediaRecorder()
            rec.setAudioSource(MediaRecorder.AudioSource.MIC)
            rec.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            rec.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            rec.setOutputFile(file.absolutePath)
            rec.prepare()
            rec.start()
            recorder = rec
        }
    }

    if (showPaper) {
        AlertDialog(
            onDismissRequest = { showPaper = false },
            title = { Text("纸张") },
            text = {
                Column {
                    Papers.all.forEach { (id, name) ->
                        TextButton(onClick = { vm.setPaper(id); showPaper = false }) { Text(name) }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showPaper = false }) { Text("关闭") } },
        )
    }
    if (showReminder) {
        ReminderDialog(onDismiss = { showReminder = false }, onSave = { at, lead, repeat ->
            vm.saveReminder(at, lead, repeat)
            showReminder = false
        })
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
        CropDialog(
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
    block: NoteBlock,
    highlight: Boolean,
    indentDefault: Boolean,
    onChange: ((NoteBlock) -> NoteBlock) -> Unit,
    onToggle: () -> Unit,
) {
    val bg = if (highlight) MaterialTheme.colorScheme.secondary.copy(alpha = 0.15f) else Color.Transparent
    when (block) {
        is NoteBlock.Paragraph -> OutlinedTextField(
            value = block.text,
            onValueChange = { text -> onChange { (it as NoteBlock.Paragraph).copy(text = text) } },
            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp).background(bg),
            textStyle = TextStyle(
                fontSize = 17.sp,
                textIndent = if (block.firstLineIndent || indentDefault) TextIndent(firstLine = 28.sp) else TextIndent.None,
            ),
            placeholder = { Text("写点什么…") },
        )
        is NoteBlock.Todo -> Row(Modifier.fillMaxWidth().background(bg), verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = block.checked, onCheckedChange = { onToggle() })
            OutlinedTextField(
                value = block.text,
                onValueChange = { text -> onChange { (it as NoteBlock.Todo).copy(text = text) } },
                modifier = Modifier.weight(1f),
                textStyle = TextStyle(textDecoration = if (block.checked) TextDecoration.LineThrough else TextDecoration.None),
                placeholder = { Text("待办事项") },
            )
        }
        is NoteBlock.Bullet -> Row(Modifier.fillMaxWidth().padding(start = if (block.indent) 20.dp else 0.dp).background(bg), verticalAlignment = Alignment.CenterVertically) {
            Text("•  ", style = MaterialTheme.typography.titleMedium)
            OutlinedTextField(
                value = block.text,
                onValueChange = { text -> onChange { (it as NoteBlock.Bullet).copy(text = text) } },
                modifier = Modifier.weight(1f),
            )
        }
        is NoteBlock.Attachment -> Text(
            block.plainText() + " 已插入",
            modifier = Modifier.fillMaxWidth().padding(12.dp).background(bg),
            color = MaterialTheme.colorScheme.primary,
        )
    }
}

@Composable
private fun ReminderDialog(onDismiss: () -> Unit, onSave: (Long, Int, String) -> Unit) {
    var lead by remember { mutableStateOf(0) }
    var repeat by remember { mutableStateOf(RepeatRules.NONE) }
    val cal = remember { Calendar.getInstance().apply { add(Calendar.HOUR_OF_DAY, 1) } }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("笔记提醒") },
        text = {
            Column {
                Text("将在约一小时后提醒，可改提前量和重复。")
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(0, 5, 15, 30, 60, 1440).forEach { m ->
                        FilterChip(selected = lead == m, onClick = { lead = m }, label = { Text(if (m == 1440) "1天" else "${m}分") })
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(
                        RepeatRules.NONE to "不重复",
                        RepeatRules.DAILY to "每天",
                        RepeatRules.WEEKLY to "每周",
                        RepeatRules.MONTHLY to "每月",
                        RepeatRules.YEARLY to "每年",
                    ).forEach { (id, label) ->
                        FilterChip(selected = repeat == id, onClick = { repeat = id }, label = { Text(label) })
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onSave(cal.timeInMillis, lead, repeat) }) { Text("保存") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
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

@Composable
fun CropDialog(bytes: ByteArray, onDismiss: () -> Unit, onCropped: (Bitmap) -> Unit, onUseOriginal: () -> Unit) {
    val src = remember(bytes) { decodeBitmap(bytes) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("裁剪图片") },
        text = { Text("将按中心正方形裁剪，也可直接使用原图。") },
        confirmButton = {
            TextButton(onClick = {
                if (src == null) onUseOriginal() else {
                    val size = minOf(src.width, src.height)
                    val x = (src.width - size) / 2
                    val y = (src.height - size) / 2
                    onCropped(Bitmap.createBitmap(src, x, y, size, size))
                }
            }) { Text("裁剪") }
        },
        dismissButton = {
            Row {
                TextButton(onClick = onUseOriginal) { Text("原图") }
                TextButton(onClick = onDismiss) { Text("取消") }
            }
        },
    )
}

private fun Color.luminance(): Float = 0.2126f * red + 0.7152f * green + 0.0722f * blue
