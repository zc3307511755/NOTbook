package app.superbook.notes.domain

object ArchiveSearch {
    const val EMPTY_TITLE = "已归档里没有找到匹配的笔记"
    const val EMPTY_BODY = "可以换个搜索词，或清除搜索后再看已归档。"
    const val CLEAR = "清除搜索"
    const val PLACEHOLDER = "搜索已归档的标题或正文"

    fun matches(title: String, body: String, query: String): Boolean {
        val needle = query.trim()
        if (needle.isEmpty()) return true
        return title.contains(needle, ignoreCase = true) || body.contains(needle, ignoreCase = true)
    }

    fun isArchivedCandidate(deletedAt: Long?, archivedAt: Long?): Boolean =
        deletedAt == null && archivedAt != null
}
