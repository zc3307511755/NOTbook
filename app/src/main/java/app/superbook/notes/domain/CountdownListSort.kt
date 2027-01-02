package app.superbook.notes.domain

import java.text.Collator
import java.util.Locale

data class CountdownListSortItem(
    val uuid: String,
    val title: String,
    val eventAt: Long,
    val pinned: Boolean,
)

object CountdownListSort {
    const val DEFAULT = "date"
    const val DATE = "date"
    const val NAME = "name"

    fun normalize(value: String?): String = when (value) {
        NAME -> NAME
        else -> DATE
    }

    fun label(value: String?): String = when (normalize(value)) {
        NAME -> "名称"
        else -> "日期"
    }

    fun arrange(items: List<CountdownListSortItem>, sort: String?): List<CountdownListSortItem> {
        val mode = normalize(sort)
        val pinned = items.filter { it.pinned }
        val unpinned = items.filter { !it.pinned }
        return arrangeGroup(pinned, mode) + arrangeGroup(unpinned, mode)
    }

    private fun arrangeGroup(group: List<CountdownListSortItem>, mode: String): List<CountdownListSortItem> =
        group.sortedWith(comparator(mode))

    private fun comparator(mode: String): Comparator<CountdownListSortItem> = when (mode) {
        NAME -> {
            val collator = Collator.getInstance(Locale.CHINA).apply { strength = Collator.SECONDARY }
            Comparator { left, right ->
                val byName = collator.compare(left.title.trim(), right.title.trim())
                if (byName != 0) byName else left.uuid.compareTo(right.uuid)
            }
        }
        else -> compareBy<CountdownListSortItem> { it.eventAt }
            .thenBy { it.uuid }
    }
}
