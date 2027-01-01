package app.superbook.notes.domain

object TagNotesSearch {
    const val PLACEHOLDER = "搜索这个标签下的标题或正文"
    const val EMPTY_TITLE = "这个标签下没有找到匹配的笔记"
    const val EMPTY_BODY = "可以换个搜索词，或清除搜索后再看这个标签的笔记。这次搜索只查找未归档、未删除笔记的标题和可见正文，不会代替主页的笔记搜索。"
    const val CLEAR = "清除搜索"

    fun matches(title: String, body: String, query: String): Boolean {
        val needle = query.trim()
        if (needle.isEmpty()) return true
        return title.contains(needle, ignoreCase = true) || body.contains(needle, ignoreCase = true)
    }
}
