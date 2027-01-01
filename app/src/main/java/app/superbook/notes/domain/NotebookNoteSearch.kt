package app.superbook.notes.domain

object NotebookNoteSearch {
    const val PLACEHOLDER = "搜索这个笔记本里的笔记"
    const val EMPTY_TITLE = "这个笔记本里没有找到匹配的笔记"
    const val EMPTY_BODY = "可以换个搜索词，或清除搜索后再看这个笔记本里的笔记。这次搜索只查找当前笔记本里未归档、未删除的笔记标题和可见正文。"
    const val CLEAR = "清除搜索"
    const val LOCKED = "请先解锁笔记本后再搜索"

    fun matches(title: String, body: String, query: String): Boolean {
        val needle = query.trim()
        if (needle.isEmpty()) return true
        return title.contains(needle, ignoreCase = true) || body.contains(needle, ignoreCase = true)
    }

    fun isLiveInNotebook(
        notebookUuid: String?,
        targetNotebookUuid: String?,
        deletedAt: Long?,
        archivedAt: Long?,
    ): Boolean = deletedAt == null && archivedAt == null && notebookUuid == targetNotebookUuid
}
