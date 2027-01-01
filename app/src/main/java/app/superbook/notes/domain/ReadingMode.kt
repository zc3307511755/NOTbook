package app.superbook.notes.domain

object ReadingMode {
    const val MENU = "阅读模式"
    const val EXIT = "退出阅读模式"
    const val STATUS = "阅读模式"
    const val LOCKED = "请先解锁后再进入阅读模式。锁定笔记的正文保持隐藏。"
    const val LOCAL_ONLY = "阅读模式只在本机查看，不会上传笔记。"

    fun canEnter(locked: Boolean, missing: Boolean): Boolean = !locked && !missing

    fun refuseIfLocked(locked: Boolean, missing: Boolean): String? =
        if (!canEnter(locked, missing)) LOCKED else null
}
