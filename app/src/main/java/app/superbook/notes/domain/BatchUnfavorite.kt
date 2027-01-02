package app.superbook.notes.domain

data class BatchUnfavoriteResult(
    val unfavoritedIds: List<String>,
    val skippedLocked: Int,
) {
    val unfavoritedCount: Int get() = unfavoritedIds.size
}

object BatchUnfavorite {
    const val ACTION = "取消收藏所选"
    const val SELECT_ALL = "全选"
    const val CLEAR_SELECTION = "取消选择"
    const val NONE_SELECTED = "还没有选择要取消收藏的笔记。"
    const val LOCKED_HINT = "锁定笔记本里的标题要先解锁才能选择。"

    fun selectableIds(visibleIds: List<String>, lockedIds: Set<String>): List<String> =
        visibleIds.filter { it !in lockedIds }

    fun pruneSelection(selectedIds: Set<String>, visibleIds: Collection<String>, lockedIds: Set<String>): Set<String> {
        val allowed = selectableIds(visibleIds.toList(), lockedIds).toSet()
        return selectedIds.filter { it in allowed }.toSet()
    }

    fun successMessage(result: BatchUnfavoriteResult): String {
        val count = result.unfavoritedCount
        val locked = result.skippedLocked
        return when {
            count == 0 && locked > 0 ->
                if (locked == 1) {
                    "这条笔记已锁定，请先解锁后再取消收藏。"
                } else {
                    "所选 $locked 条笔记都已锁定，请先解锁后再取消收藏。"
                }
            count == 0 -> "没有可取消收藏的笔记。"
            else -> buildString {
                if (count == 1) {
                    append("已取消收藏 1 条笔记。笔记仍留在原来的笔记本。")
                } else {
                    append("已取消收藏 $count 条笔记。笔记仍留在原来的笔记本。")
                }
                if (locked > 0) {
                    append(" 有 $locked 条锁定笔记未取消收藏，请先解锁。")
                }
            }
        }
    }
}
