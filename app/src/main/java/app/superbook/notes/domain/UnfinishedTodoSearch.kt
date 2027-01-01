package app.superbook.notes.domain

import app.superbook.notes.domain.model.NoteBlock
import app.superbook.notes.domain.model.NoteDocument

object UnfinishedTodoSearch {
    const val PLACEHOLDER = "搜索标题、笔记本或未完成待办"
    const val EMPTY_TITLE = "没有找到匹配的未完成待办"
    const val EMPTY_BODY = "可以换个搜索词，或清除搜索后再看未完成待办。这次搜索只查找未归档、未删除笔记的标题、笔记本名称和可见未完成待办，不会代替主页的笔记搜索。"
    const val CLEAR = "清除搜索"

    fun unfinishedText(document: NoteDocument): String =
        document.blocks.filterIsInstance<NoteBlock.Todo>()
            .filter { !it.checked }
            .joinToString("\n") { it.text }

    fun matches(title: String, notebookName: String, todoText: String, query: String): Boolean {
        val needle = query.trim()
        if (needle.isEmpty()) return true
        return title.contains(needle, ignoreCase = true) ||
            notebookName.contains(needle, ignoreCase = true) ||
            todoText.contains(needle, ignoreCase = true)
    }

    fun filter(items: List<UnfinishedTodoItem>, query: String): List<UnfinishedTodoItem> =
        items.filter { item ->
            if (item.locked) return@filter false
            matches(item.title, item.notebookName, item.todoText, query)
        }
}
