package app.superbook.notes.domain

data class HighlightRange(val start: Int, val end: Int)

object SearchHighlight {
    fun ranges(text: String, query: String): List<HighlightRange> {
        val needle = query.trim()
        if (text.isEmpty() || needle.isEmpty()) return emptyList()
        val haystack = text.lowercase()
        val target = needle.lowercase()
        val found = mutableListOf<HighlightRange>()
        var from = 0
        while (from <= haystack.length - target.length) {
            val index = haystack.indexOf(target, from)
            if (index < 0) break
            found += HighlightRange(index, index + target.length)
            from = index + target.length.coerceAtLeast(1)
        }
        return found
    }

    fun snippetAround(text: String, query: String, maxChars: Int = 80): String {
        val compact = text.replace('\n', ' ').trim()
        if (compact.length <= maxChars) return compact
        val first = ranges(compact, query).firstOrNull()
        if (first == null) return compact.take(maxChars)
        val padding = ((maxChars - (first.end - first.start)).coerceAtLeast(0)) / 2
        val start = (first.start - padding).coerceAtLeast(0)
        val end = (start + maxChars).coerceAtMost(compact.length)
        val adjustedStart = (end - maxChars).coerceAtLeast(0)
        val slice = compact.substring(adjustedStart, end)
        return buildString {
            if (adjustedStart > 0) append("…")
            append(slice)
            if (end < compact.length) append("…")
        }
    }
}
