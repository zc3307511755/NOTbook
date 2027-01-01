package app.superbook.notes.ui.editor

import android.media.MediaPlayer
import android.widget.MediaController
import android.widget.VideoView
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import app.superbook.notes.AppContainer
import app.superbook.notes.domain.AttachmentDisplay
import app.superbook.notes.domain.model.AttachmentKind
import app.superbook.notes.domain.model.NoteBlock
import coil.compose.AsyncImage
import java.io.File

@Composable
fun AttachmentPreview(
    container: AppContainer,
    noteId: String,
    notebookUuid: String?,
    block: NoteBlock.Attachment,
) {
    var file by remember(block.attachmentId) { mutableStateOf<File?>(null) }
    var sizeBytes by remember(block.attachmentId) { mutableStateOf<Long?>(null) }
    var missing by remember(block.attachmentId) { mutableStateOf(false) }
    var recordMissing by remember(block.attachmentId) { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(block.attachmentId, notebookUuid) {
        file = null
        missing = false
        recordMissing = false
        error = null
        val loaded = runCatching {
            val att = container.repo.attachmentsFor(noteId).firstOrNull { it.uuid == block.attachmentId }
                ?: container.repo.findAttachment(block.attachmentId)
            if (att == null) {
                recordMissing = true
                missing = true
                sizeBytes = null
                return@runCatching null
            }
            sizeBytes = att.sizeBytes
            val stored = runCatching { container.files.fileFor(att.relativePath) }.getOrNull()
            if (stored == null || !stored.isFile) {
                missing = true
                return@runCatching null
            }
            val key = notebookUuid?.let { container.session.notebookKey(it) }
            container.files.readableFile(att.relativePath, if (att.encrypted) key else null, att.uuid)
        }
        loaded.onSuccess { file = it }.onFailure {
            missing = true
            error = it.message
        }
    }
    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Text(
            AttachmentDisplay.rowSummary(block.kind, sizeBytes, missing),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        when {
            missing -> Text(
                error?.takeIf { it.isNotBlank() && !it.contains("附件文件缺失") }
                    ?: AttachmentDisplay.missingMessage(recordMissing),
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(top = 4.dp),
            )
            file == null -> Text("正在加载附件…", color = MaterialTheme.colorScheme.onSurfaceVariant)
            block.kind == AttachmentKind.IMAGE || block.kind == AttachmentKind.SIGNATURE -> {
                AsyncImage(
                    model = file,
                    contentDescription = if (block.kind == AttachmentKind.SIGNATURE) "签名" else "图片",
                    modifier = Modifier.fillMaxWidth().height(220.dp),
                    contentScale = ContentScale.Fit,
                )
            }
            block.kind == AttachmentKind.VIDEO -> VideoPreview(file!!)
            block.kind == AttachmentKind.AUDIO -> AudioPreview(file!!)
        }
    }
}

@Composable
private fun VideoPreview(file: File) {
    AndroidView(
        modifier = Modifier.fillMaxWidth().height(220.dp),
        factory = { context ->
            VideoView(context).apply {
                setVideoPath(file.absolutePath)
                val controller = MediaController(context)
                controller.setAnchorView(this)
                setMediaController(controller)
                setOnPreparedListener { seekTo(1) }
                setOnErrorListener { _, _, _ -> true }
            }
        },
        update = { view ->
            if (view.tag != file.absolutePath) {
                view.tag = file.absolutePath
                view.setVideoPath(file.absolutePath)
            }
        },
        onRelease = { view ->
            runCatching { view.stopPlayback() }
        },
    )
}

@Composable
private fun AudioPreview(file: File) {
    var playing by remember(file.absolutePath) { mutableStateOf(false) }
    var failed by remember(file.absolutePath) { mutableStateOf(false) }
    var durationSec by remember(file.absolutePath) { mutableStateOf(0) }
    val player = remember(file.absolutePath) { MediaPlayer() }
    DisposableEffect(file.absolutePath) {
        val prepared = runCatching {
            player.setDataSource(file.absolutePath)
            player.setOnCompletionListener { playing = false }
            player.prepare()
            durationSec = (player.duration / 1000).coerceAtLeast(0)
        }.isSuccess
        if (!prepared) {
            failed = true
            runCatching { player.release() }
        }
        onDispose {
            playing = false
            runCatching { player.stop() }
            runCatching { player.release() }
        }
    }
    Column {
        Text(if (failed) "无法播放这段录音" else "录音", color = if (failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
        if (!failed) {
            TextButton(onClick = {
                if (playing) {
                    player.pause()
                    playing = false
                } else {
                    player.start()
                    playing = true
                }
            }) { Text(if (playing) "暂停" else "播放") }
            Text(
                "$durationSec 秒",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
