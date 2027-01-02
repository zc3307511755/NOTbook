package app.superbook.notes.domain

import java.text.Collator
import java.util.Locale

data class NotebookListSortItem(
    val uuid: String,
    val name: String,
    val pinned: Boolean,
    val liveCount: Int?,
    val manualIndex: Int,
)

object NotebookListSort {
    const val DEFAULT = "manual"
    const val MANUAL = "manual"
    const val NAME = "name"
    const val COUNT = "count"
    const val MANUAL_ONLY_MOVE = "上移和下移只在手动顺序时可用。"

    fun normalize(value: String?): String = when (value) {
        NAME -> NAME
        COUNT -> COUNT
        else -> MANUAL
    }

    fun label(value: String?): String = when (normalize(value)) {
        NAME -> "名称"
        COUNT -> "笔记数量"
        else -> "手动顺序"
    }

    fun showsManualMove(value: String?): Boolean = normalize(value) == MANUAL

    fun arrange(items: List<NotebookListSortItem>, sort: String?): List<NotebookListSortItem> {
        val mode = normalize(sort)
        val pinned = items.filter { it.pinned }
        val unpinned = items.filter { !it.pinned }
        return arrangeGroup(pinned, mode) + arrangeGroup(unpinned, mode)
    }

    private fun arrangeGroup(group: List<NotebookListSortItem>, mode: String): List<NotebookListSortItem> {
        if (mode == MANUAL) return group.sortedBy { it.manualIndex }
        val unlocked = group.filter { it.liveCount != null }
        val lockedHidden = group.filter { it.liveCount == null }.sortedBy { it.manualIndex }
        val sortedUnlocked = when (mode) {
            NAME -> {
                val collator = Collator.getInstance(Locale.CHINA)
                unlocked.sortedWith { left, right ->
                    val byName = collator.compare(left.name.trim(), right.name.trim())
                    if (byName != 0) byName else left.uuid.compareTo(right.uuid)
                }
            }
            COUNT -> unlocked.sortedWith(
                compareByDescending<NotebookListSortItem> { it.liveCount ?: 0 }
                    .thenBy { it.manualIndex }
                    .thenBy { it.uuid },
            )
            else -> unlocked.sortedBy { it.manualIndex }
        }
        return sortedUnlocked + lockedHidden
    }
}
