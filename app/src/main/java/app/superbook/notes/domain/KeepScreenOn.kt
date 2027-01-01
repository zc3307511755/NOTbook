package app.superbook.notes.domain

object KeepScreenOn {
    const val TITLE = "写笔记时保持屏幕常亮"
    const val HINT =
        "默认关闭。打开后，正在写的笔记会保持屏幕常亮。离开编辑器后恢复原来的熄屏时间。锁屏和打不开的锁定笔记不会因此常亮。这项选择只留在这台手机。"

    fun shouldKeepAwake(
        enabled: Boolean,
        editorOpen: Boolean,
        noteReady: Boolean,
        noteLocked: Boolean,
        noteMissing: Boolean,
        appLocked: Boolean,
    ): Boolean = enabled && editorOpen && noteReady && !noteLocked && !noteMissing && !appLocked
}
