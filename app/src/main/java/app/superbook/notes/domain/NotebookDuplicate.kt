package app.superbook.notes.domain

object NotebookDuplicate {
    const val ACTION = "复制笔记本"
    const val LOCKED = "请先解锁后再复制笔记本"
    const val COPY_SUFFIX = "副本"
    const val LOCAL_ONLY = "复制后的笔记本只留在这台手机。"

    fun copyName(name: String): String {
        val trimmed = name.trim().ifBlank { "未命名笔记本" }
        val suffix = " $COPY_SUFFIX"
        return trimmed + suffix
    }
}
