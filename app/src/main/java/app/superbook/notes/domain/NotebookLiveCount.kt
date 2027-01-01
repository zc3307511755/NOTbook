package app.superbook.notes.domain

import app.superbook.notes.data.db.NoteEntity
import app.superbook.notes.data.db.NotebookEntity

object NotebookLiveCount {
    const val UNCATEGORIZED_ID = "__uncategorized__"
    const val UNCATEGORIZED_LABEL = "未分类"
    const val LOCKED_CUE = "解锁后可见"

    fun isLive(note: NoteEntity): Boolean = note.deletedAt == null && note.archivedAt == null

    fun liveNotes(notes: List<NoteEntity>): List<NoteEntity> = notes.filter(::isLive)

    fun countForNotebook(notes: List<NoteEntity>, notebookUuid: String): Int =
        liveNotes(notes).count { it.notebookUuid == notebookUuid }

    fun uncategorizedCount(notes: List<NoteEntity>): Int =
        liveNotes(notes).count { it.notebookUuid == null }

    fun countsByNotebook(notes: List<NoteEntity>): Map<String, Int> =
        liveNotes(notes)
            .mapNotNull { it.notebookUuid }
            .groupingBy { it }
            .eachCount()

    fun subtitle(
        notebook: NotebookEntity,
        unlocked: Boolean,
        count: Int,
    ): String {
        val encryption = if (notebook.encrypted) "已加密" else "本地笔记本"
        val pin = if (notebook.pinnedAt != null) NotebookPin.MARK else null
        val notesLabel = if (notebook.encrypted && !unlocked) LOCKED_CUE else "$count 条笔记"
        return listOfNotNull(pin, encryption, notesLabel).joinToString(" · ")
    }

    fun uncategorizedSubtitle(count: Int): String = "$count 条笔记"

    fun revealsHiddenCount(notebook: NotebookEntity, unlocked: Boolean): Boolean =
        notebook.encrypted && !unlocked
}
