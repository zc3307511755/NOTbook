package app.superbook.notes.domain

import app.superbook.notes.domain.model.NoteBlock
import app.superbook.notes.domain.model.NoteDocument

data class UnfinishedTodoItem(
    val uuid: String,
    val title: String,
    val notebookName: String,
    val unchecked: Int,
    val locked: Boolean,
    val todoText: String = "",
    val updatedAt: Long = 0L,
)

object UnfinishedTodos {
    const val TITLE = "未完成待办"
    const val EMPTY_TITLE = "没有未完成的待办"
    const val EMPTY_BODY = "勾完一条笔记里的最后一项待办并保存后，这条笔记会从这里消失。"
    const val LOCKED_TITLE = "已锁定的笔记"
    const val LOCKED_HINT = "解锁笔记本后才能看到标题和待办。"
    const val SKIPPED_LOCKED = "有锁定笔记本尚未解锁，其中的标题和待办不会显示。"

    fun uncheckedCount(document: NoteDocument): Int =
        document.blocks.filterIsInstance<NoteBlock.Todo>().count { !it.checked }

    fun isLive(deletedAt: Long?, archivedAt: Long?): Boolean = deletedAt == null && archivedAt == null

    fun shouldList(deletedAt: Long?, archivedAt: Long?, locked: Boolean, unchecked: Int): Boolean {
        if (!isLive(deletedAt, archivedAt)) return false
        if (locked) return false
        return unchecked > 0
    }

    fun uncheckedLabel(count: Int): String = "还有 $count 项未完成"
}
