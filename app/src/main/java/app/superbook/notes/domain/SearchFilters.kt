package app.superbook.notes.domain

data class SearchFilters(
    val notebookUuid: String? = null,
    val uncategorizedOnly: Boolean = false,
    val tagUuids: Set<String> = emptySet(),
    val attachmentKind: String? = null,
    val pinnedOnly: Boolean = false,
    val favoriteOnly: Boolean = false,
    val reminderOnly: Boolean = false,
) {
    fun isActive(): Boolean =
        notebookUuid != null ||
            uncategorizedOnly ||
            tagUuids.isNotEmpty() ||
            !attachmentKind.isNullOrBlank() ||
            pinnedOnly ||
            favoriteOnly ||
            reminderOnly
}

data class SearchableNote(
    val uuid: String,
    val notebookUuid: String?,
    val pinned: Boolean,
    val favorite: Boolean,
    val hasReminder: Boolean,
    val attachmentKinds: Set<String>,
    val tagUuids: Set<String>,
    val visible: Boolean,
)

object SearchFilterMath {
    fun matches(note: SearchableNote, filters: SearchFilters): Boolean {
        if (!note.visible) return false
        if (filters.uncategorizedOnly && note.notebookUuid != null) return false
        if (filters.notebookUuid != null && note.notebookUuid != filters.notebookUuid) return false
        if (filters.pinnedOnly && !note.pinned) return false
        if (filters.favoriteOnly && !note.favorite) return false
        if (filters.reminderOnly && !note.hasReminder) return false
        if (!filters.attachmentKind.isNullOrBlank() && filters.attachmentKind !in note.attachmentKinds) return false
        if (filters.tagUuids.isNotEmpty() && filters.tagUuids.none { it in note.tagUuids }) return false
        return true
    }
}
