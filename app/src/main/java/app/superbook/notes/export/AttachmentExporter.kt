package app.superbook.notes.export

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import app.superbook.notes.AppContainer
import app.superbook.notes.domain.AttachmentExportPlan
import java.io.File

data class AttachmentExportResult(
    val exported: Int,
    val missing: Int,
    val message: String,
)

object AttachmentExporter {
    suspend fun previewNote(container: AppContainer, noteId: String): String {
        requireUnlocked(container, noteId)
        val attachments = container.repo.attachmentsFor(noteId)
        if (attachments.isEmpty()) error(AttachmentExportPlan.EMPTY)
        return buildString {
            append(AttachmentExportPlan.PRIVACY_NOTICE)
            append("\n\n")
            append("将导出 ${attachments.size} 个原始附件文件。请选择保存文件夹。")
        }
    }

    suspend fun writeNoteToTree(
        context: Context,
        container: AppContainer,
        noteId: String,
        treeUri: Uri,
    ): AttachmentExportResult {
        requireUnlocked(container, noteId)
        val note = container.repo.requireOpenNote(noteId)
        val attachments = container.repo.attachmentsFor(noteId)
        if (attachments.isEmpty()) error(AttachmentExportPlan.EMPTY)
        val tree = DocumentFile.fromTreeUri(context, treeUri) ?: error("无法打开所选文件夹")
        if (!tree.canWrite()) error("所选文件夹不可写")
        val key = if (note.encrypted) {
            val notebookId = note.notebookUuid ?: error(AttachmentExportPlan.LOCKED_NOTE)
            container.session.notebookKey(notebookId) ?: error(AttachmentExportPlan.LOCKED_NOTE)
        } else {
            null
        }
        val used = mutableSetOf<String>()
        var exported = 0
        var missing = 0
        attachments.forEach { attachment ->
            val name = AttachmentExportPlan.originalFileName(attachment, used)
            val bytes = runCatching {
                val file = container.files.readableFile(
                    attachment.relativePath,
                    if (attachment.encrypted || attachment.relativePath.endsWith(".sbx")) key else null,
                    "export-${attachment.uuid}",
                )
                file.readBytes()
            }.getOrNull()
            if (bytes == null) {
                missing += 1
                return@forEach
            }
            tree.findFile(name)?.delete()
            val mime = attachment.mimeType.ifBlank { "application/octet-stream" }
            val dest = tree.createFile(mime, name) ?: error("无法在所选文件夹创建 $name")
            context.contentResolver.openOutputStream(dest.uri, "w")?.use { out ->
                out.write(bytes)
                out.flush()
            } ?: error("无法写入 $name")
            exported += 1
        }
        if (exported == 0) error(if (missing > 0) "附件文件缺失，没有导出任何文件" else AttachmentExportPlan.EMPTY)
        val extra = if (missing > 0) "有 $missing 个附件文件缺失，已跳过。" else ""
        return AttachmentExportResult(
            exported = exported,
            missing = missing,
            message = "${AttachmentExportPlan.SUCCESS_PREFIX} 已保存 $exported 个文件。$extra".trim(),
        )
    }

    suspend fun writeNoteToDirectory(
        container: AppContainer,
        noteId: String,
        directory: File,
    ): AttachmentExportResult {
        requireUnlocked(container, noteId)
        val note = container.repo.requireOpenNote(noteId)
        val attachments = container.repo.attachmentsFor(noteId)
        if (attachments.isEmpty()) error(AttachmentExportPlan.EMPTY)
        directory.mkdirs()
        val key = if (note.encrypted) {
            val notebookId = note.notebookUuid ?: error(AttachmentExportPlan.LOCKED_NOTE)
            container.session.notebookKey(notebookId) ?: error(AttachmentExportPlan.LOCKED_NOTE)
        } else {
            null
        }
        val used = mutableSetOf<String>()
        var exported = 0
        var missing = 0
        attachments.forEach { attachment ->
            val name = AttachmentExportPlan.originalFileName(attachment, used)
            val bytes = runCatching {
                container.files.readableFile(
                    attachment.relativePath,
                    if (attachment.encrypted || attachment.relativePath.endsWith(".sbx")) key else null,
                    "export-${attachment.uuid}",
                ).readBytes()
            }.getOrNull()
            if (bytes == null) {
                missing += 1
                return@forEach
            }
            File(directory, name).writeBytes(bytes)
            exported += 1
        }
        if (exported == 0) error(if (missing > 0) "附件文件缺失，没有导出任何文件" else AttachmentExportPlan.EMPTY)
        val extra = if (missing > 0) "有 $missing 个附件文件缺失，已跳过。" else ""
        return AttachmentExportResult(
            exported = exported,
            missing = missing,
            message = "${AttachmentExportPlan.SUCCESS_PREFIX} 已保存 $exported 个文件。$extra".trim(),
        )
    }

    private suspend fun requireUnlocked(container: AppContainer, noteId: String) {
        val appLocked = container.settings.lockEnabled() && !container.session.appUnlocked
        val note = container.repo.getNote(noteId) ?: error("笔记不存在")
        val notebook = note.notebookUuid?.let { container.repo.getNotebook(it) }
        val notebookLocked = notebook?.encrypted == true && !container.session.isNotebookUnlocked(notebook.uuid)
        val noteLocked = notebookLocked || (note.encrypted && (note.notebookUuid == null || container.session.notebookKey(note.notebookUuid) == null))
        AttachmentExportPlan.refuseIfLocked(appLocked, noteLocked)?.let { error(it) }
        container.repo.requireOpenNote(noteId)
    }
}
