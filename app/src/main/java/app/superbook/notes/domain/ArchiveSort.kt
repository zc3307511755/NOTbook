package app.superbook.notes.domain

import java.text.Collator
import java.util.Locale

data class ArchiveSortNote(
    val uuid: String,
    val title: String,
    val updatedAt: Long,
    val archivedAt: Long?,
)

object ArchiveSort {
    const val DEFAULT = "archived"
    const val ARCHIVED = "archived"
    const val UPDATED = "updated"
    const val TITLE = "title"

    fun normalize(value: String?): String = when (value) {
        UPDATED -> UPDATED
        TITLE -> TITLE
        else -> ARCHIVED
    }

    fun label(value: String?): String = when (normalize(value)) {
        UPDATED -> "更新时间"
        TITLE -> "标题"
        else -> "归档时间"
    }

    fun arrange(notes: List<ArchiveSortNote>, sort: String?): List<ArchiveSortNote> {
        val mode = normalize(sort)
        return notes.sortedWith(comparator(mode))
    }

    private fun comparator(mode: String): Comparator<ArchiveSortNote> = when (mode) {
        UPDATED -> compareByDescending<ArchiveSortNote> { it.updatedAt }
            .thenByDescending { it.archivedAt ?: 0L }
            .thenBy { it.uuid }
        TITLE -> {
            val collator = Collator.getInstance(Locale.CHINA)
            Comparator { left, right ->
                val byTitle = collator.compare(left.title.trim(), right.title.trim())
                if (byTitle != 0) byTitle else left.uuid.compareTo(right.uuid)
            }
        }
        else -> compareByDescending<ArchiveSortNote> { it.archivedAt ?: 0L }
            .thenByDescending { it.updatedAt }
            .thenBy { it.uuid }
    }
}
