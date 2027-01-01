package app.superbook.notes.domain

object NotebookOrder {
    const val UP = "上移"
    const val DOWN = "下移"

    fun move(ids: List<String>, uuid: String, delta: Int): List<String> {
        if (delta == 0) return ids
        val index = ids.indexOf(uuid)
        if (index < 0) return ids
        val target = index + delta
        if (target !in ids.indices) return ids
        val next = ids.toMutableList()
        val item = next.removeAt(index)
        next.add(target, item)
        return next
    }

    fun canMoveUp(ids: List<String>, uuid: String): Boolean = ids.indexOf(uuid) > 0

    fun canMoveDown(ids: List<String>, uuid: String): Boolean {
        val index = ids.indexOf(uuid)
        return index >= 0 && index < ids.lastIndex
    }

    fun groupedIds(pinnedIds: List<String>, unpinnedIds: List<String>): List<String> =
        pinnedIds + unpinnedIds

    fun groupFor(uuid: String, pinnedIds: List<String>, unpinnedIds: List<String>): List<String> =
        if (uuid in pinnedIds) pinnedIds else unpinnedIds
}
