package app.superbook.notes.domain

object EditorTextSize {
    const val SMALL = "small"
    const val STANDARD = "standard"
    const val LARGE = "large"

    fun normalize(value: String?): String = when (value) {
        SMALL, LARGE -> value
        else -> STANDARD
    }

    fun label(value: String?): String = when (normalize(value)) {
        SMALL -> "小"
        LARGE -> "大"
        else -> "标准"
    }

    fun bodySp(value: String?): Float = when (normalize(value)) {
        SMALL -> 15f
        LARGE -> 20f
        else -> 17f
    }

    fun headingSp(value: String?): Float = when (normalize(value)) {
        SMALL -> 19f
        LARGE -> 26f
        else -> 22f
    }

    fun compactSp(value: String?): Float = when (normalize(value)) {
        SMALL -> 13f
        LARGE -> 18f
        else -> 15f
    }
}
