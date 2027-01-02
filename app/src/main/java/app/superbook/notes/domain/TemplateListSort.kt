package app.superbook.notes.domain

import java.text.Collator
import java.util.Locale

data class TemplateListSortItem(
    val uuid: String,
    val name: String,
    val builtIn: Boolean,
    val savedIndex: Int,
    val pinned: Boolean = false,
)

object TemplateListSort {
    const val DEFAULT = "default"
    const val SAVED = "default"
    const val NAME = "name"

    fun normalize(value: String?): String = when (value) {
        NAME -> NAME
        else -> SAVED
    }

    fun label(value: String?): String = when (normalize(value)) {
        NAME -> "名称"
        else -> "默认顺序"
    }

    fun arrange(items: List<TemplateListSortItem>, sort: String?): List<TemplateListSortItem> {
        val mode = normalize(sort)
        val withinGroup = if (mode == NAME) {
            nameComparator()
        } else {
            compareByDescending<TemplateListSortItem> { it.builtIn }
                .thenBy { it.savedIndex }
                .thenBy { it.uuid }
        }
        return items.sortedWith(compareByDescending<TemplateListSortItem> { it.pinned }.then(withinGroup))
    }

    private fun nameComparator(): Comparator<TemplateListSortItem> {
        val collator = Collator.getInstance(Locale.CHINA).apply { strength = Collator.SECONDARY }
        return Comparator { left, right ->
            val byName = collator.compare(left.name.trim(), right.name.trim())
            if (byName != 0) byName else left.uuid.compareTo(right.uuid)
        }
    }
}
