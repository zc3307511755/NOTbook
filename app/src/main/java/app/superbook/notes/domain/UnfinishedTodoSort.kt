package app.superbook.notes.domain

import java.text.Collator
import java.util.Locale

object UnfinishedTodoSort {
    const val DEFAULT = "updated"
    const val UPDATED = "updated"
    const val TITLE = "title"
    const val UNCHECKED = "unchecked"

    fun normalize(value: String?): String = when (value) {
        TITLE -> TITLE
        UNCHECKED -> UNCHECKED
        else -> UPDATED
    }

    fun label(value: String?): String = when (normalize(value)) {
        TITLE -> "标题"
        UNCHECKED -> "未完成数量"
        else -> "更新时间"
    }

    fun arrange(items: List<UnfinishedTodoItem>, sort: String?): List<UnfinishedTodoItem> {
        val visible = items.filter { !it.locked }
        return visible.sortedWith(comparator(normalize(sort)))
    }

    private fun comparator(mode: String): Comparator<UnfinishedTodoItem> = when (mode) {
        TITLE -> titleComparator()
        UNCHECKED -> compareByDescending<UnfinishedTodoItem> { it.unchecked }
            .then(titleComparator())
        else -> compareByDescending<UnfinishedTodoItem> { it.updatedAt }
            .thenBy { it.uuid }
    }

    private fun titleComparator(): Comparator<UnfinishedTodoItem> {
        val collator = Collator.getInstance(Locale.CHINA).apply { strength = Collator.SECONDARY }
        return Comparator { left, right ->
            val byTitle = collator.compare(left.title.trim(), right.title.trim())
            if (byTitle != 0) byTitle else left.uuid.compareTo(right.uuid)
        }
    }
}
