package app.superbook.notes.widget

import app.superbook.notes.data.db.NoteEntity

object WidgetNotes {
    fun pick(notes: List<NoteEntity>, limit: Int = 3): List<NoteEntity> {
        return notes.sortedWith(
            compareBy<NoteEntity> { it.pinnedAt == null }
                .thenByDescending { it.pinnedAt ?: 0L }
                .thenByDescending { it.updatedAt },
        ).take(limit)
    }
}
