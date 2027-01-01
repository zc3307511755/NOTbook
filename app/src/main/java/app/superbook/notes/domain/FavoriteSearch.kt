package app.superbook.notes.domain

object FavoriteSearch {
    const val PLACEHOLDER = "搜索收藏的标题或正文"
    const val EMPTY_TITLE = "收藏里没有找到匹配的笔记"
    const val EMPTY_BODY = "可以换个搜索词，或清除搜索后再看收藏。这次搜索只查找未归档、未删除的收藏笔记标题和可见正文，不会代替主页的笔记搜索。"
    const val CLEAR = "清除搜索"

    fun matches(title: String, body: String, query: String): Boolean {
        val needle = query.trim()
        if (needle.isEmpty()) return true
        return title.contains(needle, ignoreCase = true) || body.contains(needle, ignoreCase = true)
    }

    fun isLiveFavorite(favoritedAt: Long?, deletedAt: Long?, archivedAt: Long?): Boolean =
        favoritedAt != null && deletedAt == null && archivedAt == null
}
