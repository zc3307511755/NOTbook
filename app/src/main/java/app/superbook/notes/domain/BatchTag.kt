package app.superbook.notes.domain

data class BatchTagResult(
    val taggedIds: List<String>,
    val skippedLocked: Int,
    val tagName: String,
) {
    val taggedCount: Int get() = taggedIds.size
}

object BatchTag {
    const val ACTION = "标签"
    const val DIALOG_TITLE = "添加标签"
    const val NEW_TAG = "新标签"
    const val EXISTING = "已有标签"
    const val EMPTY_TAGS = "还没有标签，可以新建一个。"
    const val CONFIRM = "添加"

    fun snackbarMessage(result: BatchTagResult): String {
        val tagged = result.taggedCount
        val locked = result.skippedLocked
        val name = result.tagName
        return when {
            tagged == 0 && locked > 0 ->
                if (locked == 1) {
                    "这条笔记已锁定，请先解锁后再添加标签。"
                } else {
                    "所选 $locked 条笔记都已锁定，请先解锁后再添加标签。"
                }
            tagged == 0 -> "没有可添加标签的笔记"
            locked > 0 && tagged == 1 ->
                "已给 1 条笔记加上标签「$name」。有 $locked 条锁定笔记未处理，请先解锁。"
            locked > 0 ->
                "已给 $tagged 条笔记加上标签「$name」。有 $locked 条锁定笔记未处理，请先解锁。"
            tagged == 1 -> "已加上标签「$name」。"
            else -> "已给 $tagged 条笔记加上标签「$name」。"
        }
    }
}
