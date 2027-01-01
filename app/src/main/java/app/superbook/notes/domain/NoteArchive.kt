package app.superbook.notes.domain

object NoteArchive {
    const val LOCKED_TITLE = "已锁定的笔记"
    const val LOCKED_HINT = "解锁笔记本后才能打开或取消归档。"
    const val ARCHIVE_LOCKED = "请先解锁笔记本"
    const val EMPTY_TITLE = "还没有归档的笔记"
    const val EMPTY_BODY = "归档后的笔记会离开时间线，仍留在这台手机。可从这里打开或取消归档。"

    fun isArchived(archivedAt: Long?): Boolean = archivedAt != null

    fun leavesLiveLists(deletedAt: Long?, archivedAt: Long?): Boolean =
        deletedAt != null || archivedAt != null
}
