package app.superbook.notes.domain

object ListDensity {
    const val COMFORTABLE = "comfortable"
    const val COMPACT = "compact"

    fun normalize(value: String?): String =
        if (value == COMPACT) COMPACT else COMFORTABLE

    fun isCompact(value: String?): Boolean = normalize(value) == COMPACT

    fun label(value: String?): String = if (isCompact(value)) "紧凑" else "舒适"
}
