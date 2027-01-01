package app.superbook.notes.domain

object ListTextSize {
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

    fun titleSp(value: String?): Float = when (normalize(value)) {
        SMALL -> 16f
        LARGE -> 21f
        else -> 18f
    }

    fun titleLineHeightSp(value: String?): Float = when (normalize(value)) {
        SMALL -> 21f
        LARGE -> 28f
        else -> 24f
    }

    fun snippetSp(value: String?): Float = when (normalize(value)) {
        SMALL -> 15f
        LARGE -> 20f
        else -> 17f
    }

    fun snippetLineHeightSp(value: String?): Float = when (normalize(value)) {
        SMALL -> 20f
        LARGE -> 26f
        else -> 22f
    }

    fun metaSp(value: String?): Float = when (normalize(value)) {
        SMALL -> 12f
        LARGE -> 15f
        else -> 13f
    }

    fun metaLineHeightSp(value: String?): Float = when (normalize(value)) {
        SMALL -> 16f
        LARGE -> 20f
        else -> 18f
    }
}
