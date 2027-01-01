package app.superbook.notes.domain

data class BatchFavoriteResult(
    val changedIds: List<String>,
    val skippedLocked: Int,
    val favorited: Boolean,
) {
    val changedCount: Int get() = changedIds.size
}

object BatchFavorite {
    const val ACTION = "收藏"
    const val CANCEL = "取消收藏"

    fun shouldFavorite(unlockedFavoriteFlags: List<Boolean>): Boolean =
        unlockedFavoriteFlags.isEmpty() || unlockedFavoriteFlags.any { !it }

    fun snackbarMessage(result: BatchFavoriteResult): String {
        val changed = result.changedCount
        val locked = result.skippedLocked
        val verb = if (result.favorited) "已收藏" else "已取消收藏"
        return when {
            changed == 0 && locked > 0 ->
                if (locked == 1) {
                    "这条笔记已锁定，请先解锁后再收藏。"
                } else {
                    "所选 $locked 条笔记都已锁定，请先解锁后再收藏。"
                }
            changed == 0 -> "没有可收藏的笔记"
            locked > 0 && changed == 1 ->
                "$verb 1 条笔记。有 $locked 条锁定笔记未处理，请先解锁。"
            locked > 0 ->
                "$verb $changed 条笔记。有 $locked 条锁定笔记未处理，请先解锁。"
            changed == 1 -> "$verb。"
            else -> "$verb $changed 条笔记。"
        }
    }
}
