package app.superbook.notes.domain

data class BatchUnarchiveResult(
    val unarchivedIds: List<String>,
    val skippedLocked: Int,
    val missingNotebook: Int,
) {
    val unarchivedCount: Int get() = unarchivedIds.size
}

object BatchUnarchive {
    const val ACTION = "取消归档所选"
    const val SELECT_ALL = "全选"
    const val CLEAR_SELECTION = "取消选择"
    const val NONE_SELECTED = "还没有选择要取消归档的笔记。"
    const val LOCKED_HINT = "锁定笔记本里的标题要先解锁才能选择。"

    fun selectableIds(visibleIds: List<String>, lockedIds: Set<String>): List<String> =
        visibleIds.filter { it !in lockedIds }

    fun pruneSelection(selectedIds: Set<String>, visibleIds: Collection<String>, lockedIds: Set<String>): Set<String> {
        val allowed = selectableIds(visibleIds.toList(), lockedIds).toSet()
        return selectedIds.filter { it in allowed }.toSet()
    }

    fun successMessage(result: BatchUnarchiveResult): String {
        val count = result.unarchivedCount
        val locked = result.skippedLocked
        val missing = result.missingNotebook
        return when {
            count == 0 && locked > 0 ->
                if (locked == 1) {
                    "这条笔记已锁定，请先解锁后再取消归档。"
                } else {
                    "所选 $locked 条笔记都已锁定，请先解锁后再取消归档。"
                }
            count == 0 -> "没有可取消归档的笔记。"
            else -> buildString {
                if (count == 1) {
                    append("已取消归档 1 条笔记，回到原来的笔记本。")
                } else {
                    append("已取消归档 $count 条笔记，回到原来的笔记本。")
                }
                if (locked > 0) {
                    append(" 有 $locked 条锁定笔记未取消归档，请先解锁。")
                }
                if (missing > 0) {
                    append(" 有 $missing 条笔记原来的笔记本已不在，已按单条取消归档的方式处理。")
                }
            }
        }
    }
}
