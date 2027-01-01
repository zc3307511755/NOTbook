package app.superbook.notes.domain

object NoteHistory {
    const val MENU = "历史版本"
    const val LOCKED = "请先解锁后再查看或恢复历史版本"
    const val EMPTY = "还没有历史版本"
    const val EMPTY_HINT = "保存过的较早内容会出现在这里。历史只留在这台手机。"
    const val PREVIEW = "预览"
    const val RESTORE = "恢复这个版本"
    const val RESTORED = "已恢复这个版本。刚才的内容也留在历史里，可以再恢复回来。"
    const val LIMIT = 10
    const val PRIVACY = "历史版本只保存在这台手机，不会上传。"

    fun refuseIfLocked(locked: Boolean): String? = if (locked) LOCKED else null

    fun shouldKeepSnapshot(previousPlain: String, latestHistoryPlain: String?): Boolean {
        if (previousPlain.isBlank()) return false
        if (latestHistoryPlain != null && latestHistoryPlain == previousPlain) return false
        return true
    }

    fun trimToLimit(count: Int, limit: Int = LIMIT): Int = (count - limit).coerceAtLeast(0)
}
