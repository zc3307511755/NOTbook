package app.superbook.notes.domain

import java.text.Collator
import java.util.Locale

data class TimelineSortNote(
    val uuid: String,
    val title: String,
    val createdAt: Long,
    val updatedAt: Long,
    val pinnedAt: Long?,
)

object TimelineSort {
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

    fun arrange(notes: List<TimelineSortNote>, sort: String?): List<TimelineSortNote> {
        val mode = normalize(sort)
        val pinned = notes.filter { it.pinnedAt != null }.sortedWith(
            compareByDescending<TimelineSortNote> { it.pinnedAt ?: 0L }.thenBy { it.uuid },
        )
        val rest = notes.filter { it.pinnedAt == null }.sortedWith(comparator(mode))
        return pinned + rest
    }

    fun groupStamp(note: TimelineSortNote, sort: String?): Long = when (normalize(sort)) {
        CREATED -> note.createdAt
        TITLE -> note.updatedAt
        else -> note.updatedAt
    }

    fun usesDateGroups(sort: String?): Boolean = normalize(sort) != TITLE

    private fun comparator(mode: String): Comparator<TimelineSortNote> = when (mode) {
        CREATED -> compareByDescending<TimelineSortNote> { it.createdAt }
            .thenByDescending { it.updatedAt }
            .thenBy { it.uuid }
        TITLE -> {
            val collator = Collator.getInstance(Locale.CHINA)
            Comparator { left, right ->
                val byTitle = collator.compare(left.title.trim(), right.title.trim())
                if (byTitle != 0) byTitle else left.uuid.compareTo(right.uuid)
            }
        }
        else -> compareByDescending<TimelineSortNote> { it.updatedAt }
            .thenByDescending { it.createdAt }
            .thenBy { it.uuid }
    }
}
