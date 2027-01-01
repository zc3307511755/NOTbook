package app.superbook.notes.domain

object TagNotes {
    const val EMPTY_TITLE = "没有可见笔记使用这个标签"
    const val EMPTY_BODY = "归档和回收站里的笔记不会出现。锁定笔记本未解锁时，其中的笔记也不会显示标题或正文。"
    const val OPEN_HINT = "查看使用这个标签的笔记"

    fun isLive(deletedAt: Long?, archivedAt: Long?): Boolean =
        deletedAt == null && archivedAt == null

    fun notebookLabel(notebookName: String?, uncategorized: String = "未分类"): String =
        notebookName?.takeIf { it.isNotBlank() } ?: uncategorized
}
