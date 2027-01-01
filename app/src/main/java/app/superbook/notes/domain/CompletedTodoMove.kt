package app.superbook.notes.domain

import app.superbook.notes.domain.model.NoteBlock

object CompletedTodoMove {
    const val TITLE = "已完成待办移到后面"
    const val HINT =
        "默认关闭，待办顺序保持不变。打开后，勾选一项待办并保存笔记时，这项待办会移到同一条笔记里最后一项未完成待办的后面。取消勾选不会自动移回。段落、列表、引用、代码、表格、分割线和附件会留在原处，除非这项待办必须经过它们才能到达未完成待办后面。锁定的笔记要先解锁才能改待办。这项选择只留在这台手机。"

    fun placeAfterLastUnchecked(blocks: List<NoteBlock>, checkedId: String): List<NoteBlock> {
        val currentIndex = blocks.indexOfFirst { it.id == checkedId }
        if (currentIndex < 0) return blocks
        val checked = blocks[currentIndex] as? NoteBlock.Todo ?: return blocks
        if (!checked.checked) return blocks
        val lastUnchecked = blocks.indexOfLast { it is NoteBlock.Todo && !it.checked }
        if (lastUnchecked < 0) return blocks
        if (currentIndex == lastUnchecked + 1) return blocks
        val next = blocks.toMutableList()
        val item = next.removeAt(currentIndex)
        val insertAfter = next.indexOfLast { it is NoteBlock.Todo && !it.checked }
        if (insertAfter < 0) return blocks
        next.add(insertAfter + 1, item)
        return next
    }
}
