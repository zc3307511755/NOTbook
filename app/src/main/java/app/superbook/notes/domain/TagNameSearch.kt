package app.superbook.notes.domain

object TagNameSearch {
    const val PLACEHOLDER = "搜索标签名称"
    const val EMPTY_TITLE = "没有找到匹配的标签"
    const val EMPTY_BODY = "可以换个名称，或清除搜索后再看全部标签。这次搜索只匹配标签名称。"
    const val CLEAR = "清除搜索"

    fun matches(name: String, query: String): Boolean {
        val needle = query.trim()
        if (needle.isEmpty()) return true
        return name.contains(needle, ignoreCase = true)
    }

    fun <T> filter(items: List<T>, query: String, nameOf: (T) -> String): List<T> =
        items.filter { matches(nameOf(it), query) }
}
