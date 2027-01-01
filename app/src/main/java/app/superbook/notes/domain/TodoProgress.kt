package app.superbook.notes.domain

import app.superbook.notes.domain.model.NoteBlock
import app.superbook.notes.domain.model.NoteDocument

data class TodoProgressCounts(
    val done: Int,
    val total: Int,
) {
    fun label(): String = "待办 $done/$total"
}

object TodoProgress {
    fun counts(document: NoteDocument): TodoProgressCounts? {
        val todos = document.blocks.filterIsInstance<NoteBlock.Todo>()
        if (todos.isEmpty()) return null
        return TodoProgressCounts(done = todos.count { it.checked }, total = todos.size)
    }

    fun visibleCounts(
        document: NoteDocument?,
        encrypted: Boolean,
        unlocked: Boolean,
        cardHidden: Boolean,
    ): TodoProgressCounts? {
        if (cardHidden) return null
        if (encrypted && !unlocked) return null
        if (document == null) return null
        return counts(document)
    }
}
