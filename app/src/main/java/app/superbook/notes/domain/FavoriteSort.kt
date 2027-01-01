package app.superbook.notes.domain

import java.text.Collator
import java.util.Locale

data class FavoriteSortNote(
    val uuid: String,
    val title: String,
    val createdAt: Long,
    val updatedAt: Long,
    val favoritedAt: Long?,
)

object FavoriteSort {
    const val DEFAULT = "default"
    const val UPDATED = "updated"
    const val CREATED = "created"
    const val TITLE = "title"

    fun normalize(value: String?): String = when (value) {
        UPDATED -> UPDATED
        CREATED -> CREATED
        TITLE -> TITLE
        else -> DEFAULT
    }

    fun label(value: String?): String = when (normalize(value)) {
        UPDATED -> "更新时间"
        CREATED -> "创建时间"
        TITLE -> "标题"
        else -> "收藏时间"
    }

    fun arrange(notes: List<FavoriteSortNote>, sort: String?): List<FavoriteSortNote> {
        val mode = normalize(sort)
        return notes.sortedWith(comparator(mode))
    }

    private fun comparator(mode: String): Comparator<FavoriteSortNote> = when (mode) {
        UPDATED -> compareByDescending<FavoriteSortNote> { it.updatedAt }
            .thenByDescending { it.createdAt }
            .thenBy { it.uuid }
        CREATED -> compareByDescending<FavoriteSortNote> { it.createdAt }
            .thenByDescending { it.updatedAt }
            .thenBy { it.uuid }
        TITLE -> {
            val collator = Collator.getInstance(Locale.CHINA)
            Comparator { left, right ->
                val byTitle = collator.compare(left.title.trim(), right.title.trim())
                if (byTitle != 0) byTitle else left.uuid.compareTo(right.uuid)
            }
        }
        else -> compareByDescending<FavoriteSortNote> { it.favoritedAt ?: 0L }
            .thenBy { it.uuid }
    }
}
