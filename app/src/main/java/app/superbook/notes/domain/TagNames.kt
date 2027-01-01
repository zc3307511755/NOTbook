package app.superbook.notes.domain

object TagNames {
    fun normalize(raw: String): String = raw.trim()

    fun key(raw: String): String = normalize(raw).lowercase()

    fun isValid(raw: String): Boolean {
        val name = normalize(raw)
        return name.isNotEmpty() && name.length <= 24
    }
}
