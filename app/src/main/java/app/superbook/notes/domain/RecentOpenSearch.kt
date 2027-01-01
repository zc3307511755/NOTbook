package app.superbook.notes.domain

object RecentOpenSearch {
    const val PLACEHOLDER = "搜索最近打开的标题或正文"
    const val EMPTY_TITLE = "最近打开里没有找到匹配的笔记"
    const val EMPTY_BODY = "可以换个搜索词，或清除搜索后再看最近打开。这次搜索只查找未归档、未删除的最近打开笔记标题和可见正文，不会代替主页的笔记搜索。"
    const val CLEAR = "清除搜索"
    const val CLEAR_HISTORY = "清除最近打开"
    const val CONFIRM_TITLE = "清除最近打开"
    const val CONFIRM_BODY = "只会清除最近打开记录，不会删除、归档或把笔记放进回收站。记录只留在这台手机。"
    const val CONFIRM_ACTION = "清除"
    const val CONFIRM_CANCEL = "取消"

    fun matches(title: String, body: String, query: String): Boolean {
        val needle = query.trim()
        if (needle.isEmpty()) return true
        return title.contains(needle, ignoreCase = true) || body.contains(needle, ignoreCase = true)
    }

    fun isLiveRecent(deletedAt: Long?, archivedAt: Long?): Boolean =
        deletedAt == null && archivedAt == null
}
