package app.superbook.notes.domain

object TrashRestore {
    enum class NoteRestoreAction {
        RESTORE_NOTE,
        RESTORE_NOTE_AND_NOTEBOOK,
        NOTEBOOK_MISSING,
    }

    fun noteAction(notebookUuid: String?, notebookExists: Boolean, notebookDeleted: Boolean): NoteRestoreAction {
        if (notebookUuid.isNullOrBlank()) return NoteRestoreAction.RESTORE_NOTE
        if (!notebookExists) return NoteRestoreAction.NOTEBOOK_MISSING
        if (notebookDeleted) return NoteRestoreAction.RESTORE_NOTE_AND_NOTEBOOK
        return NoteRestoreAction.RESTORE_NOTE
    }

    fun remainingDays(deletedAt: Long, now: Long, retentionDays: Int = Limits.TRASH_RETENTION_DAYS): Int {
        val elapsed = ((now - deletedAt) / 86_400_000L).toInt().coerceAtLeast(0)
        return (retentionDays - elapsed).coerceAtLeast(0)
    }
}
