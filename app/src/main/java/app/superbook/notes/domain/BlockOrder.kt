package app.superbook.notes.domain

import app.superbook.notes.domain.model.NoteBlock

object BlockOrder {
    const val UP = "上移"
    const val DOWN = "下移"
    const val LOCKED = "请先解锁笔记本后再调整顺序"

    fun move(blocks: List<NoteBlock>, id: String, delta: Int): List<NoteBlock> {
        if (delta == 0) return blocks
        val index = blocks.indexOfFirst { it.id == id }
        if (index < 0) return blocks
        val target = index + delta
        if (target !in blocks.indices) return blocks
        val next = blocks.toMutableList()
        val item = next.removeAt(index)
        next.add(target, item)
        return next
    }

    fun canMoveUp(blocks: List<NoteBlock>, id: String): Boolean = blocks.indexOfFirst { it.id == id } > 0

    fun canMoveDown(blocks: List<NoteBlock>, id: String): Boolean {
        val index = blocks.indexOfFirst { it.id == id }
        return index >= 0 && index < blocks.lastIndex
    }
}
