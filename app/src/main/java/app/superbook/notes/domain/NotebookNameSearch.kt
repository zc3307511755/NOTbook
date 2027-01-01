package app.superbook.notes.domain

import app.superbook.notes.data.db.NotebookEntity

object NotebookNameSearch {
    const val PLACEHOLDER = "搜索笔记本名称"
    const val EMPTY_TITLE = "没有找到匹配的笔记本"
    const val EMPTY_BODY = "可以换个名称，或清除搜索后再看全部笔记本。这次搜索只匹配笔记本名称，不会搜索笔记标题或正文。"
    const val CLEAR = "清除搜索"

    fun matches(name: String, query: String): Boolean {
        val needle = query.trim()
        if (needle.isEmpty()) return true
        return name.contains(needle, ignoreCase = true)
    }

    fun visibleOnList(notebook: NotebookEntity): Boolean = notebook.deletedAt == null

    fun filter(notebooks: List<NotebookEntity>, query: String): List<NotebookEntity> =
        notebooks.filter { visibleOnList(it) && matches(it.name, query) }
}
