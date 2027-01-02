package app.superbook.notes.domain

import java.text.Collator
import java.util.Locale

object RecentOpenSort {
    const val DEFAULT = "time"
    const val TIME = "time"
    const val TITLE = "title"

    fun normalize(value: String?): String = when (value) {
        TITLE -> TITLE
        else -> TIME
    }

    fun label(value: String?): String = when (normalize(value)) {
        TITLE -> "标题"
        else -> "打开时间"
    }

    fun arrange(items: List<RecentOpenVisible>, sort: String?): List<RecentOpenVisible> {
        val mode = normalize(sort)
        if (mode == TIME) {
            return items.sortedByDescending { it.openedAt }
        }
        val visible = items.filter { !it.locked }
        val hidden = items.filter { it.locked }
        return visible.sortedWith(titleComparator()) + hidden
    }

    private fun titleComparator(): Comparator<RecentOpenVisible> {
        val collator = Collator.getInstance(Locale.CHINA).apply { strength = Collator.SECONDARY }
        return Comparator { left, right ->
            val byTitle = collator.compare(left.title.trim(), right.title.trim())
            if (byTitle != 0) byTitle else left.uuid.compareTo(right.uuid)
        }
    }
}
