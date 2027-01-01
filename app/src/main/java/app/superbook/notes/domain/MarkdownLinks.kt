package app.superbook.notes.domain

data class MarkdownLink(
    val label: String,
    val url: String,
    val raw: String,
)

/**
 * Markdown links stay inside existing block text so old JSON notes still open.
 * Opening always requires an explicit confirmation; nothing is auto-opened.
 */
object MarkdownLinks {
    private val PATTERN = Regex("""\[([^\[\]]+)]\(([^)\s]+)\)""")

    fun findAll(text: String): List<MarkdownLink> =
        PATTERN.findAll(text).mapNotNull { match ->
            val label = match.groupValues[1].trim()
            val url = match.groupValues[2].trim()
            if (label.isEmpty() || url.isEmpty()) null
            else MarkdownLink(label = label, url = url, raw = match.value)
        }.toList()

    fun format(label: String, url: String): String {
        val trimmedUrl = url.trim()
        val trimmedLabel = label.trim().ifBlank { trimmedUrl }
        return "[$trimmedLabel]($trimmedUrl)"
    }

    fun isSafeHttpUrl(url: String): Boolean {
        val trimmed = url.trim()
        if (trimmed.isEmpty() || trimmed.length > 2048) return false
        if (trimmed.any { it.isWhitespace() }) return false
        val lower = trimmed.lowercase()
        if (!lower.startsWith("https://") && !lower.startsWith("http://")) return false
        val rest = trimmed.substringAfter("://")
        return rest.isNotBlank() && !rest.startsWith("/")
    }

    fun confirmationTitle(): String = "打开链接"

    fun confirmationBody(url: String): String =
        "将打开以下地址。确认前不会跳转。\n$url"

    fun confirmAction(): String = "打开"

    fun cancelAction(): String = "取消"

    fun unsafeMessage(): String = "这个链接不是可打开的网页地址。"

    fun shouldOpen(confirmed: Boolean, url: String): Boolean = confirmed && isSafeHttpUrl(url)

    fun appendToText(existing: String, label: String, url: String): String {
        val link = format(label, url)
        val trimmed = existing.trimEnd()
        return if (trimmed.isEmpty()) link else "$trimmed $link"
    }
}
