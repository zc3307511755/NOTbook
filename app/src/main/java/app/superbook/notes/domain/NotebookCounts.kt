package app.superbook.notes.domain

import app.superbook.notes.data.db.NoteEntity

object NotebookIds {
    const val UNCATEGORIZED = "__uncategorized__"
}

fun isUncategorizedNotebook(id: String): Boolean = id == NotebookIds.UNCATEGORIZED

fun notebookBucketId(notebookUuid: String?): String =
    notebookUuid ?: NotebookIds.UNCATEGORIZED

fun notebookNoteCounts(notes: List<NoteEntity>): Map<String, Int> =
    notes.filter { it.deletedAt == null }
        .groupingBy { notebookBucketId(it.notebookUuid) }
        .eachCount()
