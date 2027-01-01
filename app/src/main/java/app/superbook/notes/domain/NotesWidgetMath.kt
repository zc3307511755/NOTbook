package app.superbook.notes.domain

import app.superbook.notes.data.db.NoteEntity
import app.superbook.notes.data.db.NotebookEntity

object NotesWidgetMath {
    const val AUTO = ""
    const val LOCKED = "已锁定"
    const val NEW_NOTE = "新建"

    fun notebookForNewNote(
        selectedUuid: String?,
        notebooks: List<NotebookEntity>,
        unlockedIds: Set<String>,
    ): String? {
        val resolved = resolvedNotebookId(selectedUuid, notebooks)
        if (resolved.isEmpty()) return null
        val notebook = notebooks.firstOrNull { it.uuid == resolved } ?: return null
        if (notebook.deletedAt != null) return null
        if (notebook.encrypted && resolved !in unlockedIds) return null
        return resolved
    }

    fun normalizeChoice(raw: String?): String = raw?.trim().orEmpty()

    fun choiceForWidget(perWidget: String?, fallback: String?): String {
        val widgetChoice = normalizeChoice(perWidget)
        if (widgetChoice.isNotEmpty()) return widgetChoice
        return normalizeChoice(fallback)
    }

    fun resolvedNotebookId(
        selectedUuid: String?,
        notebooks: List<NotebookEntity>,
    ): String {
        val chosen = normalizeChoice(selectedUuid)
        if (chosen.isEmpty()) return AUTO
        val notebook = notebooks.firstOrNull { it.uuid == chosen } ?: return AUTO
        if (notebook.deletedAt != null) return AUTO
        return chosen
    }

    fun chosenNotebookLocked(
        selectedUuid: String?,
        notebooks: List<NotebookEntity>,
        unlockedIds: Set<String>,
    ): Boolean {
        val resolved = resolvedNotebookId(selectedUuid, notebooks)
        if (resolved.isEmpty()) return false
        val notebook = notebooks.firstOrNull { it.uuid == resolved } ?: return false
        return notebook.encrypted && resolved !in unlockedIds
    }

    fun notesForWidget(
        notes: List<NoteEntity>,
        notebooks: List<NotebookEntity>,
        selectedUuid: String?,
        unlockedIds: Set<String>,
        appLocked: Boolean,
    ): List<NoteEntity> {
        if (appLocked) return emptyList()
        val liveNotebooks = notebooks.associateBy { it.uuid }
        val resolved = resolvedNotebookId(selectedUuid, notebooks)
        if (chosenNotebookLocked(selectedUuid, notebooks, unlockedIds)) return emptyList()
        return notes.filter { note ->
            if (note.deletedAt != null || note.archivedAt != null) return@filter false
            val notebook = note.notebookUuid?.let { liveNotebooks[it] }
            if (notebook?.deletedAt != null) return@filter false
            if (resolved.isNotEmpty() && note.notebookUuid != resolved) return@filter false
            val lockedNotebook = notebook?.encrypted == true || note.encrypted
            if (!lockedNotebook) true
            else note.notebookUuid != null && note.notebookUuid in unlockedIds
        }
    }
}
