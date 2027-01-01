package app.superbook.notes.domain

object EditorLineSpacing {
    const val COMPACT = "compact"
    const val STANDARD = "standard"
    const val LOOSE = "loose"

    fun normalize(value: String?): String = when (value) {
        COMPACT, LOOSE -> value
        else -> STANDARD
    }

    fun label(value: String?): String = when (normalize(value)) {
        COMPACT -> "紧凑"
        LOOSE -> "宽松"
        else -> "标准"
    }

    fun multiplier(value: String?): Float? = when (normalize(value)) {
        COMPACT -> 1.15f
        LOOSE -> 1.7f
        else -> null
    }

    fun lineHeightSp(fontSp: Float, value: String?): Float? {
        val factor = multiplier(value) ?: return null
        return fontSp * factor
    }
}
