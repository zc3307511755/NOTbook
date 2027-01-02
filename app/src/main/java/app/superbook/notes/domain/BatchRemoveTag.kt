package app.superbook.notes.domain

data class BatchRemoveTagResult(
    val changedIds: List<String>,
    val skippedLocked: Int,
    val tagName: String,
) {
    val changedCount: Int get() = changedIds.size
}

object BatchRemoveTag {
    const val ACTION = "从所选笔记移除标签"
    const val SELECT_ALL = "全选"
    const val CLEAR_SELECTION = "取消选择"
    const val NONE_SELECTED = "还没有选择要移除标签的笔记。"
    const val LOCKED_HINT = "锁定笔记本里的标题要先解锁才能选择。"
    const val KEEP_NOTES = "只会从所选笔记去掉这个标签。笔记本身和其他标签都会留下。"

    fun selectableIds(visibleIds: List<String>, lockedIds: Set<String>): List<String> =
        visibleIds.filter { it !in lockedIds }

    fun pruneSelection(selectedIds: Set<String>, visibleIds: Collection<String>, lockedIds: Set<String>): Set<String> {
        val allowed = selectableIds(visibleIds.toList(), lockedIds).toSet()
        return selectedIds.filter { it in allowed }.toSet()
    }

    fun successMessage(result: BatchRemoveTagResult): String {
        val count = result.changedCount
        val locked = result.skippedLocked
        val name = result.tagName
        return when {
            count == 0 && locked > 0 ->
                if (locked == 1) {
                    "这条笔记已锁定，请先解锁后再移除标签。"
                } else {
                    "所选 $locked 条笔记都已锁定，请先解锁后再移除标签。"
                }
            count == 0 -> "没有可移除标签的笔记。"
            else -> buildString {
                if (count == 1) {
                    append("已从 1 条笔记移除标签「$name」。笔记和其他标签都还在。")
                } else {
                    append("已从 $count 条笔记移除标签「$name」。笔记和其他标签都还在。")
                }
                if (locked > 0) {
                    append(" 有 $locked 条锁定笔记未处理，请先解锁。")
                }
            }
        }
    }
}
