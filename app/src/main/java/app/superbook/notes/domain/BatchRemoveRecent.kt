package app.superbook.notes.domain

data class BatchRemoveRecentResult(
    val removedIds: List<String>,
    val skippedLocked: Int,
) {
    val removedCount: Int get() = removedIds.size
}

object BatchRemoveRecent {
    const val ACTION = "从最近打开移除所选"
    const val SELECT_ALL = "全选"
    const val CLEAR_SELECTION = "取消选择"
    const val NONE_SELECTED = "还没有选择要从最近打开移除的笔记。"
    const val LOCKED_HINT = "锁定笔记本里的标题要先解锁才能选择。"
    const val KEEP_NOTES = "只会去掉最近打开记录。笔记本身仍留在原来的位置。"

    fun selectableIds(visibleIds: List<String>, lockedIds: Set<String>): List<String> =
        visibleIds.filter { it !in lockedIds }

    fun pruneSelection(selectedIds: Set<String>, visibleIds: Collection<String>, lockedIds: Set<String>): Set<String> {
        val allowed = selectableIds(visibleIds.toList(), lockedIds).toSet()
        return selectedIds.filter { it in allowed }.toSet()
    }

    fun successMessage(result: BatchRemoveRecentResult): String {
        val count = result.removedCount
        val locked = result.skippedLocked
        return when {
            count == 0 && locked > 0 ->
                if (locked == 1) {
                    "这条笔记已锁定，请先解锁后再从最近打开移除。"
                } else {
                    "所选 $locked 条笔记都已锁定，请先解锁后再从最近打开移除。"
                }
            count == 0 -> "没有可从最近打开移除的笔记。"
            else -> buildString {
                if (count == 1) {
                    append("已从最近打开移除 1 条记录。笔记本身还在。")
                } else {
                    append("已从最近打开移除 $count 条记录。笔记本身还在。")
                }
                if (locked > 0) {
                    append(" 有 $locked 条锁定笔记未移除，请先解锁。")
                }
            }
        }
    }
}
