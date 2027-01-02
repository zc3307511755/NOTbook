package app.superbook.notes.domain

object TagDuplicate {
    const val ACTION = "复制标签"
    const val COPY_SUFFIX = "副本"
    const val LOCAL_ONLY = "复制后的标签只留在这台手机。"
    const val ORIGINAL_STAYS = "原来的标签没有改动。"
    const val LOCKED_APP = "请先解锁后再复制标签"
    const val HIDDEN = "请先解锁后再复制这个标签"
    const val MISSING = "标签不存在"
    const val MAX_NAME = 24

    fun refuseIfAppLocked(lockEnabled: Boolean, appUnlocked: Boolean): String? =
        if (lockEnabled && !appUnlocked) LOCKED_APP else null

    fun copyName(name: String): String {
        val trimmed = name.trim().ifBlank { "未命名标签" }
        return fitName(trimmed, " $COPY_SUFFIX")
    }

    fun uniqueCopyName(name: String, existingKeys: Set<String>): String {
        val first = copyName(name)
        if (TagNames.key(first) !in existingKeys) return first
        var index = 2
        while (index < 10_000) {
            val candidate = fitName(name.trim().ifBlank { "未命名标签" }, " $COPY_SUFFIX $index")
            if (TagNames.key(candidate) !in existingKeys) return candidate
            index += 1
        }
        error("无法生成不重复的标签名称")
    }

    fun confirmation(copyName: String): String =
        "已复制标签「$copyName」。$ORIGINAL_STAYS $LOCAL_ONLY"

    private fun fitName(base: String, suffix: String): String {
        val room = (MAX_NAME - suffix.length).coerceAtLeast(1)
        val head = if (base.length <= room) base else base.take(room)
        return (head + suffix).take(MAX_NAME)
    }
}
