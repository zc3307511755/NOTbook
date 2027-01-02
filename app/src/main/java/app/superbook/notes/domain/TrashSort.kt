package app.superbook.notes.domain

import java.text.Collator
import java.util.Locale

data class TrashSortNote(
    val uuid: String,
    val title: String,
    val deletedAt: Long?,
)

object TrashSort {
    const val DEFAULT = "deleted"
    const val DELETED = "deleted"
    const val TITLE = "title"

    fun normalize(value: String?): String = when (value) {
        TITLE -> TITLE
        else -> DELETED
    }

    fun label(value: String?): String = when (normalize(value)) {
        TITLE -> "标题"
        else -> "删除时间"
    }

    fun arrange(notes: List<TrashSortNote>, sort: String?): List<TrashSortNote> {
        val mode = normalize(sort)
        return notes.sortedWith(comparator(mode))
    }

    private fun comparator(mode: String): Comparator<TrashSortNote> = when (mode) {
        TITLE -> {
            val collator = Collator.getInstance(Locale.CHINA)
            Comparator { left, right ->
                val byTitle = collator.compare(left.title.trim(), right.title.trim())
                if (byTitle != 0) byTitle else left.uuid.compareTo(right.uuid)
            }
        }
        else -> compareByDescending<TrashSortNote> { it.deletedAt ?: 0L }
            .thenBy { it.uuid }
    }
}
