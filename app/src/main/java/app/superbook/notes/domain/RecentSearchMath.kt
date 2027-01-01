package app.superbook.notes.domain

object RecentSearchMath {
    const val MAX_ITEMS = 8
    const val MAX_QUERY_LENGTH = 40

    fun remember(existing: List<String>, query: String): List<String> {
        val needle = normalize(query) ?: return existing
        val next = mutableListOf(needle)
        existing.forEach { item ->
            val kept = normalize(item) ?: return@forEach
            if (!kept.equals(needle, ignoreCase = true) && next.none { it.equals(kept, ignoreCase = true) }) {
                next += kept
            }
        }
        return next.take(MAX_ITEMS)
    }

    fun clear(): List<String> = emptyList()

    fun visibleSuggestions(
        recent: List<String>,
        lockedNotebookNames: Collection<String>,
    ): List<String> {
        val locked = lockedNotebookNames.map { it.trim() }.filter { it.isNotEmpty() }
        return recent.mapNotNull { normalize(it) }.filter { query ->
            locked.none { name ->
                query.equals(name, ignoreCase = true) ||
                    name.contains(query, ignoreCase = true) ||
                    query.contains(name, ignoreCase = true)
            }
        }
    }

    fun shouldRetain(query: String, lockedNotebookNames: Collection<String>): Boolean {
        val needle = normalize(query) ?: return false
        return visibleSuggestions(listOf(needle), lockedNotebookNames).isNotEmpty()
    }

    fun normalize(query: String): String? {
        val trimmed = query.trim().replace(Regex("\\s+"), " ")
        if (trimmed.isEmpty()) return null
        return trimmed.take(MAX_QUERY_LENGTH)
    }
}
