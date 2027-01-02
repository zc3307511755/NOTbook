package app.superbook.notes.domain

object UnusedTags {
    const val ACTION = "删除未使用的标签"
    const val EMPTY = "没有未使用的标签，没有删除任何标签。"
    const val LOCKED_APP = "请先解锁后再删除未使用的标签"
    const val CONFIRM = "删除"
    const val KEEP_NOTES = "删除未使用的标签不会删除任何笔记。"
    const val DEFINITION = "未使用的标签是没有挂到任何笔记上的标签，包括正在使用、已归档、回收站和锁定笔记本里的笔记。"

    fun refuseIfAppLocked(lockEnabled: Boolean, appUnlocked: Boolean): String? =
        if (lockEnabled && !appUnlocked) LOCKED_APP else null

    fun unusedIds(allTagIds: Collection<String>, usedTagIds: Collection<String>): List<String> {
        val used = usedTagIds.toSet()
        return allTagIds.filter { it !in used }
    }

    fun confirmBody(count: Int): String =
        "将删除 $count 个未使用的标签。$KEEP_NOTES $DEFINITION"

    fun successMessage(count: Int): String =
        "已删除 $count 个未使用的标签。笔记没有改动。"
}
