package app.superbook.notes.domain

object TemplatePin {
    const val PIN = "置顶"
    const val UNPIN = "取消置顶"
    const val PINNED = "已置顶"
    const val LOCKED_APP = "请先解锁后再置顶模板"

    fun actionLabel(pinned: Boolean): String = if (pinned) UNPIN else PIN

    fun refuseIfAppLocked(lockEnabled: Boolean, appUnlocked: Boolean): String? =
        if (lockEnabled && !appUnlocked) LOCKED_APP else null
}
