package app.superbook.notes.domain

object CountdownNameSearch {
    const val PLACEHOLDER = "搜索倒数日名称"
    const val EMPTY_TITLE = "没有找到匹配的倒数日"
    const val EMPTY_BODY = "可以换个名称，或清除搜索后再看全部倒数日。这次搜索只匹配倒数日名称。"
    const val CLEAR = "清除搜索"
    const val LOCKED_WIDGET_TITLE = "已锁定"

    fun matches(name: String, query: String): Boolean {
        val needle = query.trim()
        if (needle.isEmpty()) return true
        return name.contains(needle, ignoreCase = true)
    }

    fun <T> filter(items: List<T>, query: String, nameOf: (T) -> String): List<T> =
        items.filter { matches(nameOf(it), query) }

    fun widgetTitle(appLocked: Boolean, countdownName: String?): String =
        if (appLocked) LOCKED_WIDGET_TITLE else countdownName.orEmpty()
}
