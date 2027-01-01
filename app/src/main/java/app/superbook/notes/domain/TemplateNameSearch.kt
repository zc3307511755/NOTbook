package app.superbook.notes.domain

object TemplateNameSearch {
    const val PLACEHOLDER = "搜索模板名称"
    const val EMPTY_TITLE = "没有找到匹配的模板"
    const val EMPTY_BODY = "可以换个名称，或清除搜索后再看全部模板。这次搜索只匹配模板名称。"
    const val CLEAR = "清除搜索"

    fun matches(name: String, query: String): Boolean {
        val needle = query.trim()
        if (needle.isEmpty()) return true
        return name.contains(needle, ignoreCase = true)
    }

    fun <T> filter(items: List<T>, query: String, nameOf: (T) -> String): List<T> =
        items.filter { matches(nameOf(it), query) }
}
