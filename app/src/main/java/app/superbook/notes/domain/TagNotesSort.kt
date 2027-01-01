package app.superbook.notes.domain

import java.text.Collator
import java.util.Locale

data class TagNotesSortNote(
    val uuid: String,
    val title: String,
    val createdAt: Long,
    val updatedAt: Long,
)

object TagNotesSort {
    const val DEFAULT = "updated"
    const val UPDATED = "updated"
    const val CREATED = "created"
    const val TITLE = "title"

    fun normalize(value: String?): String = when (value) {
        CREATED -> CREATED
        TITLE -> TITLE
        else -> UPDATED
    }

    fun label(value: String?): String = when (normalize(value)) {
        CREATED -> "创建时间"
        TITLE -> "标题"
        else -> "更新时间"
    }

    fun arrange(notes: List<TagNotesSortNote>, sort: String?): List<TagNotesSortNote> {
        val mode = normalize(sort)
        return notes.sortedWith(comparator(mode))
    }

    private fun comparator(mode: String): Comparator<TagNotesSortNote> = when (mode) {
        CREATED -> compareByDescending<TagNotesSortNote> { it.createdAt }
            .thenByDescending { it.updatedAt }
            .thenBy { it.uuid }
        TITLE -> {
            val collator = Collator.getInstance(Locale.CHINA)
            Comparator { left, right ->
                val byTitle = collator.compare(left.title.trim(), right.title.trim())
                if (byTitle != 0) byTitle else left.uuid.compareTo(right.uuid)
            }
        }
        else -> compareByDescending<TagNotesSortNote> { it.updatedAt }
            .thenByDescending { it.createdAt }
            .thenBy { it.uuid }
    }
}
