package app.superbook.notes.domain

object TrashSearch {
    const val EMPTY_TITLE = "回收站里没有找到匹配的笔记"
    const val EMPTY_BODY = "可以换个搜索词，或清除搜索后再看回收站。"
    const val CLEAR = "清除搜索"
    const val PLACEHOLDER = "搜索回收站里的标题或正文"

    fun matches(title: String, body: String, query: String): Boolean {
        val needle = query.trim()
        if (needle.isEmpty()) return true
        return title.contains(needle, ignoreCase = true) || body.contains(needle, ignoreCase = true)
    }
}
