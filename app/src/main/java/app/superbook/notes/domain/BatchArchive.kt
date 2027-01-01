package app.superbook.notes.domain

data class BatchArchiveResult(
    val archivedIds: List<String>,
    val skippedLocked: Int,
) {
    val archivedCount: Int get() = archivedIds.size
}

object BatchArchive {
    const val ACTION = "归档"
    const val UNDO = "撤销"
    const val CONFIRM = "归档"
    const val CONFIRM_BODY =
        "归档后笔记会离开时间线、笔记本列表、收藏、最近打开、日历和普通搜索，但仍留在这台手机。可在设置的已归档里找回。归档不是删除。"

    fun confirmTitle(count: Int): String = if (count > 1) "归档 $count 条笔记" else "归档笔记"

    fun snackbarMessage(result: BatchArchiveResult): String {
        val archived = result.archivedCount
        val locked = result.skippedLocked
        return when {
            archived == 0 && locked > 0 ->
                if (locked == 1) {
                    "这条笔记已锁定，请先解锁后再归档。"
                } else {
                    "所选 $locked 条笔记都已锁定，请先解锁后再归档。"
                }
            archived == 0 -> "没有可归档的笔记"
            locked > 0 && archived == 1 ->
                "已归档 1 条笔记。有 $locked 条锁定笔记未归档，请先解锁。可在设置的已归档里找回。"
            locked > 0 ->
                "已归档 $archived 条笔记。有 $locked 条锁定笔记未归档，请先解锁。可在设置的已归档里找回。"
            archived == 1 -> "已归档。可在设置的已归档里找回。"
            else -> "已归档 $archived 条笔记。可在设置的已归档里找回。"
        }
    }
}
