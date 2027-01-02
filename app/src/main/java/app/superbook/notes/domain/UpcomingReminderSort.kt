package app.superbook.notes.domain

import java.text.Collator
import java.util.Locale

object UpcomingReminderSort {
    const val DEFAULT = "time"
    const val TIME = "time"
    const val TITLE = "title"

    fun normalize(value: String?): String = when (value) {
        TITLE -> TITLE
        else -> TIME
    }

    fun label(value: String?): String = when (normalize(value)) {
        TITLE -> "标题"
        else -> "提醒时间"
    }

    fun arrange(items: List<UpcomingReminderItem>, sort: String?): List<UpcomingReminderItem> {
        val mode = normalize(sort)
        if (mode == TIME) {
            return items.sortedBy { it.fireAt }
        }
        val visible = items.filter { !it.titleHidden }
        val hidden = items.filter { it.titleHidden }
        return visible.sortedWith(titleComparator()) + hidden
    }

    private fun titleComparator(): Comparator<UpcomingReminderItem> {
        val collator = Collator.getInstance(Locale.CHINA).apply { strength = Collator.SECONDARY }
        return Comparator { left, right ->
            val byTitle = collator.compare(left.title.trim(), right.title.trim())
            if (byTitle != 0) byTitle else left.id.compareTo(right.id)
        }
    }
}
