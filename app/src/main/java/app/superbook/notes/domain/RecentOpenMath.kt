package app.superbook.notes.domain

import kotlinx.serialization.Serializable

@Serializable
data class RecentOpenEntry(
    val uuid: String,
    val openedAt: Long,
)

data class RecentOpenVisible(
    val uuid: String,
    val title: String,
    val locked: Boolean,
    val openedAt: Long,
)

object RecentOpenMath {
    const val MAX_ITEMS = 20
    const val LOCKED_TITLE = "已锁定的笔记"

    fun remove(existing: List<RecentOpenEntry>, ids: Collection<String>): List<RecentOpenEntry> {
        val drop = ids.map { it.trim() }.filter { it.isNotEmpty() }.toSet()
        if (drop.isEmpty()) return existing
        return existing.filter { it.uuid !in drop }
    }

    fun remember(existing: List<RecentOpenEntry>, uuid: String, openedAt: Long): List<RecentOpenEntry> {
        val id = uuid.trim()
        if (id.isEmpty()) return existing.take(MAX_ITEMS)
        val next = mutableListOf(RecentOpenEntry(id, openedAt))
        existing.forEach { item ->
            val kept = item.uuid.trim()
            if (kept.isNotEmpty() && kept != id && next.none { it.uuid == kept }) {
                next += RecentOpenEntry(kept, item.openedAt)
            }
        }
        return next.take(MAX_ITEMS)
    }

    fun visible(
        entries: List<RecentOpenEntry>,
        resolve: (String) -> RecentOpenCandidate?,
    ): List<RecentOpenVisible> {
        return entries.mapNotNull { entry ->
            val candidate = resolve(entry.uuid) ?: return@mapNotNull null
            if (candidate.deleted || candidate.archived) return@mapNotNull null
            if (candidate.locked) {
                RecentOpenVisible(entry.uuid, LOCKED_TITLE, locked = true, openedAt = entry.openedAt)
            } else {
                RecentOpenVisible(
                    uuid = entry.uuid,
                    title = candidate.title.ifBlank { "无标题笔记" },
                    locked = false,
                    openedAt = entry.openedAt,
                )
            }
        }
    }
}

data class RecentOpenCandidate(
    val title: String,
    val locked: Boolean,
    val deleted: Boolean,
    val archived: Boolean = false,
)
