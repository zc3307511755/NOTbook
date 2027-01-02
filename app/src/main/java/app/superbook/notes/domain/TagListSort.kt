package app.superbook.notes.domain

import java.text.Collator
import java.util.Locale

data class TagListSortItem(
    val uuid: String,
    val name: String,
    val visibleCount: Int,
)

object TagListSort {
    const val DEFAULT = "name"
    const val NAME = "name"
    const val COUNT = "count"

    fun normalize(value: String?): String = when (value) {
        COUNT -> COUNT
        else -> NAME
    }

    fun label(value: String?): String = when (normalize(value)) {
        COUNT -> "笔记数量"
        else -> "名称"
    }

    fun countLabel(count: Int): String = "${count.coerceAtLeast(0)} 条笔记"

    fun arrange(items: List<TagListSortItem>, sort: String?): List<TagListSortItem> {
        val mode = normalize(sort)
        return if (mode == COUNT) {
            items.sortedWith(
                compareByDescending<TagListSortItem> { it.visibleCount }
                    .then(nameComparator()),
            )
        } else {
            items.sortedWith(nameComparator())
        }
    }

    private fun nameComparator(): Comparator<TagListSortItem> {
        val collator = Collator.getInstance(Locale.CHINA).apply { strength = Collator.SECONDARY }
        return Comparator { left, right ->
            val byName = collator.compare(left.name.trim(), right.name.trim())
            if (byName != 0) byName else left.uuid.compareTo(right.uuid)
        }
    }
}
