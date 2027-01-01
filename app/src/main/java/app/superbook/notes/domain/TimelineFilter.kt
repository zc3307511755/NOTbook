package app.superbook.notes.domain

enum class TimelineChip(val label: String) {
    ALL("全部"),
    DIARY("日记"),
    TODO("待办"),
    IDEA("灵感"),
    SHOPPING("购物"),
    UNCATEGORIZED("未分类"),
}

data class TimelineFilterNote(
    val uuid: String,
    val notebookUuid: String?,
    val notebookName: String?,
    val visible: Boolean,
)

object TimelineFilterMath {
    fun matches(note: TimelineFilterNote, chip: TimelineChip): Boolean {
        if (!note.visible) return false
        return when (chip) {
            TimelineChip.ALL -> true
            TimelineChip.UNCATEGORIZED -> note.notebookUuid == null
            else -> !note.notebookUuid.isNullOrBlank() && note.notebookName == chip.label
        }
    }

    fun filter(notes: List<TimelineFilterNote>, chip: TimelineChip): List<TimelineFilterNote> =
        notes.filter { matches(it, chip) }
}
