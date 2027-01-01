package app.superbook.notes.export

import app.superbook.notes.AppContainer
import app.superbook.notes.data.db.NoteEntity
import app.superbook.notes.domain.AllNotesExportPlan
import app.superbook.notes.domain.AllNotesMarkdownExport
import app.superbook.notes.domain.Limits
import app.superbook.notes.domain.MarkdownCodec
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

object MarkdownExporter {
    suspend fun previewNote(container: AppContainer, noteId: String): String {
        val note = container.repo.getNote(noteId) ?: error("笔记不存在")
        val doc = container.repo.decodeDocument(note)
        return buildString {
            append(MarkdownCodec.PRIVACY_NOTICE)
            append("\n\n")
            append(MarkdownCodec.exportDocument(doc).take(1200))
        }
    }

    suspend fun previewNotebook(container: AppContainer, notebookId: String): String {
        val notebook = container.repo.getNotebook(notebookId) ?: error("笔记本不存在")
        if (notebook.encrypted && !container.session.isNotebookUnlocked(notebookId)) {
            error("请先解锁笔记本后再导出")
        }
        val notes = container.repo.notesSnapshotInNotebook(notebookId).filter { it.deletedAt == null && it.archivedAt == null }
        return buildString {
            append(MarkdownCodec.PRIVACY_NOTICE)
            append("\n\n")
            append("将导出 ${notes.size} 条笔记。")
        }
    }

    suspend fun writeNote(container: AppContainer, noteId: String, target: File) {
        val note = container.repo.getNote(noteId) ?: error("笔记不存在")
        val doc = container.repo.decodeDocument(note)
        target.parentFile?.mkdirs()
        target.writeText(MarkdownCodec.exportDocument(doc))
    }

    suspend fun writeNotebook(container: AppContainer, notebookId: String, target: File) {
        val notebook = container.repo.getNotebook(notebookId) ?: error("笔记本不存在")
        if (notebook.encrypted && !container.session.isNotebookUnlocked(notebookId)) {
            error("请先解锁笔记本后再导出")
        }
        val notes = container.repo.notesSnapshotInNotebook(notebookId).filter { it.deletedAt == null && it.archivedAt == null }
        val payload = notes.map { note ->
            val doc = container.repo.decodeDocument(note)
            doc.titleFromFirstLine() to doc
        }
        target.parentFile?.mkdirs()
        target.writeText(MarkdownCodec.exportNotebook(notebook.name, payload))
    }

    suspend fun previewAllNotes(container: AppContainer): AllNotesExportPlan {
        val notes = container.repo.allNotes().filter { it.deletedAt == null && it.archivedAt == null }
        var exported = 0
        var skippedLocked = 0
        notes.forEach { note ->
            if (container.repo.isNoteLocked(note)) skippedLocked++ else exported++
        }
        return AllNotesExportPlan(exported = exported, skippedLocked = skippedLocked)
    }

    suspend fun writeAllNotesZip(container: AppContainer, target: File): AllNotesExportPlan {
        val notebooks = container.repo.allNotebooks().associateBy { it.uuid }
        val notes = container.repo.allNotes()
            .filter { it.deletedAt == null && it.archivedAt == null }
            .sortedWith(compareBy({ it.notebookUuid ?: "" }, { it.title }, { it.createdAt }))
        val usedByFolder = mutableMapOf<String, MutableSet<String>>()
        var exported = 0
        var skippedLocked = 0
        target.parentFile?.mkdirs()
        ZipOutputStream(target.outputStream()).use { zip ->
            notes.forEach { note ->
                if (container.repo.isNoteLocked(note)) {
                    skippedLocked++
                    return@forEach
                }
                val notebook = note.notebookUuid?.let { notebooks[it] }
                if (notebook?.deletedAt != null) return@forEach
                val folder = AllNotesMarkdownExport.folderName(notebook?.name)
                val used = usedByFolder.getOrPut(folder) { mutableSetOf() }
                val title = container.repo.displayTitle(note)
                val fileName = AllNotesMarkdownExport.fileName(title, used)
                val doc = container.repo.decodeDocument(note)
                zip.putNextEntry(ZipEntry(AllNotesMarkdownExport.zipPath(folder, fileName)))
                zip.write(MarkdownCodec.exportDocument(doc).encodeToByteArray())
                zip.closeEntry()
                exported++
            }
        }
        return AllNotesExportPlan(exported = exported, skippedLocked = skippedLocked)
    }

    suspend fun importAsNewNote(container: AppContainer, markdown: String, notebookUuid: String? = null): NoteEntity {
        val doc = MarkdownCodec.importAsNewDocument(markdown)
        require(doc.charCount() <= Limits.MAX_NOTE_CHARS) { "正文超过 ${Limits.MAX_NOTE_CHARS} 字" }
        return container.repo.createNote(notebookUuid = notebookUuid, document = doc)
    }
}
